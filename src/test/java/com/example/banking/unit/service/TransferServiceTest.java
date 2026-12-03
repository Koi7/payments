package com.example.banking.unit.service;

import com.example.banking.api.dto.TransferRequest;
import com.example.banking.config.TransferMetrics;
import com.example.banking.dao.entity.Transfer;
import com.example.banking.dao.repository.TransferRepository;
import com.example.banking.dao.repository.UserRepository;
import com.example.banking.service.IdempotencyKeyReusedException;
import com.example.banking.service.InsufficientFundsException;
import com.example.banking.service.RecipientNotFoundException;
import com.example.banking.service.SelfTransferException;
import com.example.banking.service.TransferResult;
import com.example.banking.service.TransferService;
import com.example.banking.service.TransferTransactionalService;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TransferServiceTest {

    @Mock
    private TransferRepository transferRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private TransferTransactionalService transferTransactionalService;

    private TransferService transferService;

    @BeforeEach
    void setUp() {
        transferService = new TransferService(
                transferRepository,
                userRepository,
                transferTransactionalService,
                new TransferMetrics(new SimpleMeterRegistry()));
    }

    @Test
    void createsValidTransferWithoutIdempotencyKey() {
        TransferRequest request = request(2L, "250.00");
        Transfer expected = transfer(10L, 1L, 2L, "250.00", null);
        when(userRepository.existsById(2L)).thenReturn(true);
        when(transferTransactionalService.execute(1L, 2L, new BigDecimal("250.00"), null))
                .thenReturn(expected);

        TransferResult result = transferService.createTransfer(1L, request, null);

        assertThat(result.isReplayed()).isFalse();
        assertThat(result.getTransfer()).isSameAs(expected);
        verify(transferRepository, never()).lockIdempotencyKey(anyString());
        verify(transferRepository, never()).findByIdempotencyKey(anyString());
    }

    @Test
    void rejectsZeroNegativeTooManyDecimalsAndOverMaxAmounts() {
        for (String amount : new String[]{"0", "-1", "10.001", "1000000000.01"}) {
            assertThatThrownBy(() -> transferService.createTransfer(1L, request(2L, amount), null))
                    .as("amount %s", amount)
                    .isInstanceOf(IllegalArgumentException.class);
        }

        verifyNoInteractions(transferRepository, userRepository, transferTransactionalService);
    }

    @Test
    void rejectsSelfTransfer() {
        assertThatThrownBy(() -> transferService.createTransfer(1L, request(1L, "10.00"), null))
                .isInstanceOf(SelfTransferException.class);

        verifyNoInteractions(transferRepository, userRepository, transferTransactionalService);
    }

    @Test
    void rejectsUnknownRecipient() {
        when(userRepository.existsById(99L)).thenReturn(false);

        assertThatThrownBy(() -> transferService.createTransfer(1L, request(99L, "10.00"), null))
                .isInstanceOf(RecipientNotFoundException.class);

        verify(transferTransactionalService, never())
                .execute(any(), any(), any(), any());
    }

    @Test
    void propagatesInsufficientFunds() {
        TransferRequest request = request(2L, "5000.00");
        when(userRepository.existsById(2L)).thenReturn(true);
        when(transferTransactionalService.execute(1L, 2L, new BigDecimal("5000.00"), null))
                .thenThrow(new InsufficientFundsException());

        assertThatThrownBy(() -> transferService.createTransfer(1L, request, null))
                .isInstanceOf(InsufficientFundsException.class);
    }

    @Test
    void replaysSameKeyAndPayloadWithoutMovingMoneyAgain() {
        TransferRequest request = request(2L, "250.00");
        Transfer existing = transfer(10L, 1L, 2L, "250.00", "key-1");
        when(transferRepository.findByIdempotencyKey("key-1"))
                .thenReturn(Optional.of(existing));

        TransferResult result = transferService.createTransfer(1L, request, "key-1");

        assertThat(result.isReplayed()).isTrue();
        assertThat(result.getTransfer()).isSameAs(existing);
        verify(transferRepository).lockIdempotencyKey("key-1");
        verify(transferTransactionalService, never())
                .execute(any(), any(), any(), any());
    }

    @Test
    void rejectsSameKeyWithDifferentPayload() {
        TransferRequest request = request(2L, "251.00");
        Transfer existing = transfer(10L, 1L, 2L, "250.00", "key-1");
        when(transferRepository.findByIdempotencyKey("key-1"))
                .thenReturn(Optional.of(existing));

        assertThatThrownBy(() -> transferService.createTransfer(1L, request, "key-1"))
                .isInstanceOf(IdempotencyKeyReusedException.class);

        verify(transferTransactionalService, never())
                .execute(any(), any(), any(), any());
    }

    @Test
    void acceptsTenIdenticalTransfersWithoutKey() {
        TransferRequest request = request(2L, "10.00");
        when(userRepository.existsById(2L)).thenReturn(true);
        AtomicLong ids = new AtomicLong(10);
        when(transferTransactionalService.execute(eq(1L), eq(2L), any(BigDecimal.class), isNull()))
                .thenAnswer(invocation -> transfer(ids.incrementAndGet(), 1L, 2L, "10.00", null));

        Set<Long> transferIds = new HashSet<>();
        for (int i = 0; i < 10; i++) {
            TransferResult result = transferService.createTransfer(1L, request, null);
            assertThat(result.isReplayed()).isFalse();
            transferIds.add(result.getTransfer().getId());
        }

        assertThat(transferIds).hasSize(10);
        verify(transferTransactionalService, times(10))
                .execute(eq(1L), eq(2L), any(BigDecimal.class), isNull());
        verify(transferRepository, never()).lockIdempotencyKey(anyString());
        verify(transferRepository, never()).findByIdempotencyKey(anyString());
    }

    private static TransferRequest request(Long toUserId, String amount) {
        TransferRequest request = new TransferRequest();
        request.setToUserId(toUserId);
        request.setAmount(new BigDecimal(amount));
        return request;
    }

    private static Transfer transfer(Long id, Long from, Long to, String amount, String key) {
        Transfer transfer = new Transfer();
        transfer.setId(id);
        transfer.setFromUserId(from);
        transfer.setToUserId(to);
        transfer.setAmount(new BigDecimal(amount));
        transfer.setIdempotencyKey(key);
        transfer.setCreatedAt(Instant.parse("2026-12-01T12:00:00Z"));
        return transfer;
    }
}
