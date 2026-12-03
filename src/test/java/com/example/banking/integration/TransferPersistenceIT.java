package com.example.banking.integration;

import com.example.banking.dao.entity.Transfer;
import com.example.banking.dao.entity.User;
import com.example.banking.dao.repository.AccountRepository;
import com.example.banking.dao.repository.TransferRepository;
import com.example.banking.service.TransferTransactionalService;
import com.example.banking.support.AbstractIntegrationTest;
import com.example.banking.support.TestDataFactory;
import com.example.banking.support.TestTokenFactory;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class TransferPersistenceIT extends AbstractIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private TestDataFactory dataFactory;

    @Autowired
    private TestTokenFactory tokenFactory;

    @Autowired
    private TransferRepository transferRepository;

    @Autowired
    private AccountRepository accountRepository;

    @Autowired
    private TransferTransactionalService transferTransactionalService;

    @Test
    void successfulTransferCreatesExactlyOneAuditRowAndReplayDoesNotDuplicateIt() throws Exception {
        User sender = dataFactory.createUserWithAccount(
                "Persistence Sender", LocalDate.of(1990, 1, 1), new BigDecimal("1000.00"));
        User recipient = dataFactory.createUserWithAccount(
                "Persistence Recipient", LocalDate.of(1991, 2, 2), new BigDecimal("0.00"));
        String key = "persist-" + UUID.randomUUID();

        mockMvc.perform(transferRequest(
                        tokenFactory.bearerTokenFor(sender.getId()),
                        recipient.getId(), "250.00", key))
                .andExpect(status().isCreated());

        List<Transfer> rows = transferRepository.findByFromUserIdOrderByIdAsc(sender.getId());
        assertThat(rows).hasSize(1);
        assertThat(rows.get(0).getFromUserId()).isEqualTo(sender.getId());
        assertThat(rows.get(0).getToUserId()).isEqualTo(recipient.getId());
        assertThat(rows.get(0).getAmount()).isEqualByComparingTo(new BigDecimal("250.00"));
        assertThat(rows.get(0).getIdempotencyKey()).isEqualTo(key);
        assertThat(rows.get(0).getCreatedAt()).isNotNull();

        mockMvc.perform(transferRequest(
                        tokenFactory.bearerTokenFor(sender.getId()),
                        recipient.getId(), "250.00", key))
                .andExpect(status().isOk());

        assertThat(transferRepository.findByFromUserIdOrderByIdAsc(sender.getId())).hasSize(1);
        assertThat(accountRepository.findByUserId(sender.getId()).orElseThrow().getBalance())
                .isEqualByComparingTo(new BigDecimal("750.00"));
        assertThat(accountRepository.findByUserId(recipient.getId()).orElseThrow().getBalance())
                .isEqualByComparingTo(new BigDecimal("250.00"));
    }

    @Test
    void failedTransfersCreateNoAuditRowsAndDoNotMoveMoney() throws Exception {
        User sender = dataFactory.createUserWithAccount(
                "Failure Sender", LocalDate.of(1992, 3, 3), new BigDecimal("1000.00"));
        User recipient = dataFactory.createUserWithAccount(
                "Failure Recipient", LocalDate.of(1993, 4, 4), new BigDecimal("0.00"));
        String token = tokenFactory.bearerTokenFor(sender.getId());

        mockMvc.perform(transferRequest(token, sender.getId(), "10.00", null))
                .andExpect(status().isBadRequest());
        mockMvc.perform(transferRequest(token, recipient.getId(), "2000.00", null))
                .andExpect(status().isConflict());
        mockMvc.perform(transferRequest(token, 999999L, "10.00", null))
                .andExpect(status().isNotFound());
        mockMvc.perform(transferRequest(token, recipient.getId(), "0.00", null))
                .andExpect(status().isBadRequest());

        assertThat(transferRepository.findByFromUserIdOrderByIdAsc(sender.getId())).isEmpty();
        assertThat(accountRepository.findByUserId(sender.getId()).orElseThrow().getBalance())
                .isEqualByComparingTo(new BigDecimal("1000.00"));
        assertThat(accountRepository.findByUserId(recipient.getId()).orElseThrow().getBalance())
                .isEqualByComparingTo(new BigDecimal("0.00"));
    }

    @Test
    void uniqueIdempotencyKeyViolationRollsBackBalanceChangesAndAuditRow() {
        User sender = dataFactory.createUserWithAccount(
                "Unique Sender", LocalDate.of(1996, 7, 7), new BigDecimal("1000.00"));
        User recipient = dataFactory.createUserWithAccount(
                "Unique Recipient", LocalDate.of(1997, 8, 8), new BigDecimal("0.00"));
        String key = "unique-" + UUID.randomUUID();

        Transfer existing = new Transfer();
        existing.setFromUserId(sender.getId());
        existing.setToUserId(recipient.getId());
        existing.setAmount(new BigDecimal("1.00"));
        existing.setIdempotencyKey(key);
        transferRepository.saveAndFlush(existing);

        assertThatThrownBy(() -> transferTransactionalService.execute(
                sender.getId(), recipient.getId(), new BigDecimal("100.00"), key))
                .isInstanceOf(DataIntegrityViolationException.class);

        assertThat(accountRepository.findByUserId(sender.getId()).orElseThrow().getBalance())
                .isEqualByComparingTo(new BigDecimal("1000.00"));
        assertThat(accountRepository.findByUserId(recipient.getId()).orElseThrow().getBalance())
                .isEqualByComparingTo(new BigDecimal("0.00"));
        assertThat(transferRepository.findByFromUserIdOrderByIdAsc(sender.getId())).hasSize(1);
    }

    @Test
    void tenTransfersWithoutKeyPersistTenRowsWithNullKeys() throws Exception {
        User sender = dataFactory.createUserWithAccount(
                "No Key Sender", LocalDate.of(1994, 5, 5), new BigDecimal("1000.00"));
        User recipient = dataFactory.createUserWithAccount(
                "No Key Recipient", LocalDate.of(1995, 6, 6), new BigDecimal("0.00"));
        String token = tokenFactory.bearerTokenFor(sender.getId());

        for (int i = 0; i < 10; i++) {
            mockMvc.perform(transferRequest(token, recipient.getId(), "10.00", null))
                    .andExpect(status().isCreated());
        }

        List<Transfer> rows = transferRepository.findByFromUserIdOrderByIdAsc(sender.getId());
        assertThat(rows).hasSize(10);
        assertThat(rows).allMatch(row -> row.getIdempotencyKey() == null);
        assertThat(rows).extracting(Transfer::getId).doesNotHaveDuplicates();
        assertThat(accountRepository.findByUserId(sender.getId()).orElseThrow().getBalance())
                .isEqualByComparingTo(new BigDecimal("900.00"));
        assertThat(accountRepository.findByUserId(recipient.getId()).orElseThrow().getBalance())
                .isEqualByComparingTo(new BigDecimal("100.00"));
    }

    private MockHttpServletRequestBuilder transferRequest(String bearerToken, Long toUserId,
                                                           String amount, String key)
            throws Exception {
        Map<String, Object> body = new HashMap<>();
        body.put("toUserId", toUserId);
        body.put("amount", new BigDecimal(amount));
        MockHttpServletRequestBuilder builder = post("/api/v1/transfers")
                .header("Authorization", bearerToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(body));
        if (key != null) {
            builder.header("Idempotency-Key", key);
        }
        return builder;
    }
}
