package com.example.banking.service;

import com.example.banking.api.dto.TransferRequest;
import com.example.banking.config.TransferMetrics;
import com.example.banking.dao.entity.Transfer;
import com.example.banking.dao.repository.TransferRepository;
import com.example.banking.dao.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.Objects;
import java.util.Optional;

@Service
public class TransferService {

    private static final Logger log = LoggerFactory.getLogger(TransferService.class);
    private static final BigDecimal MAX_AMOUNT = new BigDecimal("1000000000.00");
    private static final BigDecimal MIN_AMOUNT = new BigDecimal("0.01");
    private static final int MAX_KEY_LENGTH = 64;

    private final TransferRepository transferRepository;
    private final UserRepository userRepository;
    private final TransferTransactionalService transferTransactionalService;
    private final TransferMetrics transferMetrics;

    public TransferService(TransferRepository transferRepository,
                           UserRepository userRepository,
                           TransferTransactionalService transferTransactionalService,
                           TransferMetrics transferMetrics) {
        this.transferRepository = transferRepository;
        this.userRepository = userRepository;
        this.transferTransactionalService = transferTransactionalService;
        this.transferMetrics = transferMetrics;
    }

    @Transactional
    public TransferResult createTransfer(Long fromUserId, TransferRequest request,
                                         String idempotencyKey) {
        try {
            TransferResult result = doCreateTransfer(fromUserId, request, idempotencyKey);
            if (result.isReplayed()) {
                transferMetrics.replayed();
                log.info("Перевод повторён по ключу идемпотентности id={} fromUserId={} toUserId={} amount={}",
                        result.getTransfer().getId(), fromUserId,
                        request.getToUserId(), request.getAmount());
            } else {
                transferMetrics.success();
                log.info("Перевод выполнен id={} fromUserId={} toUserId={} amount={}",
                        result.getTransfer().getId(), fromUserId,
                        request.getToUserId(), request.getAmount());
            }
            return result;
        } catch (SelfTransferException | RecipientNotFoundException
                 | InsufficientFundsException | IdempotencyKeyReusedException
                 | IllegalArgumentException ex) {
            recordRejection(fromUserId, request, ex);
            throw ex;
        } catch (DataIntegrityViolationException ex) {
            recordRejection(fromUserId, request, ex);
            throw ex;
        }
    }

    private TransferResult doCreateTransfer(Long fromUserId, TransferRequest request,
                                            String idempotencyKey) {
        if (request == null) {
            throw new IllegalArgumentException("request is required");
        }
        BigDecimal amount = request.getAmount();
        Long toUserId = request.getToUserId();

        validateAmount(amount);
        if (toUserId == null || toUserId < 1) {
            throw new IllegalArgumentException("toUserId must be positive");
        }
        if (fromUserId == null) {
            throw new IllegalArgumentException("fromUserId is required");
        }
        if (fromUserId.equals(toUserId)) {
            throw new SelfTransferException();
        }
        validateIdempotencyKey(idempotencyKey);

        if (idempotencyKey != null) {
            // Сериализует только запросы с этим ключом, до блокировки строки счёта.
            transferRepository.lockIdempotencyKey(idempotencyKey);
            Optional<Transfer> existing = transferRepository.findByIdempotencyKey(idempotencyKey);
            if (existing.isPresent()) {
                Transfer transfer = existing.get();
                if (!samePayload(transfer, fromUserId, toUserId, amount)) {
                    throw new IdempotencyKeyReusedException();
                }
                return TransferResult.replayed(transfer);
            }
        }

        if (!userRepository.existsById(toUserId)) {
            throw new RecipientNotFoundException();
        }

        Transfer transfer = transferTransactionalService.execute(
                fromUserId, toUserId, amount, idempotencyKey);
        return TransferResult.created(transfer);
    }

    private void recordRejection(Long fromUserId, TransferRequest request, RuntimeException ex) {
        transferMetrics.rejected();
        log.warn("Перевод отклонён fromUserId={} toUserId={} amount={} reason={}",
                fromUserId,
                request == null ? null : request.getToUserId(),
                request == null ? null : request.getAmount(),
                ex.getClass().getSimpleName());
    }

    private static void validateAmount(BigDecimal amount) {
        if (amount == null) {
            throw new IllegalArgumentException("amount is required");
        }
        if (amount.signum() <= 0) {
            throw new IllegalArgumentException("amount must be positive");
        }
        if (amount.scale() > 2) {
            throw new IllegalArgumentException("amount must have at most two decimal places");
        }
        if (amount.compareTo(MAX_AMOUNT) > 0) {
            throw new IllegalArgumentException("amount exceeds the maximum");
        }
        if (amount.compareTo(MIN_AMOUNT) < 0) {
            throw new IllegalArgumentException("amount must be at least 0.01");
        }
    }

    private static void validateIdempotencyKey(String idempotencyKey) {
        if (idempotencyKey == null) {
            return;
        }
        if (idempotencyKey.isEmpty() || idempotencyKey.length() > MAX_KEY_LENGTH) {
            throw new IllegalArgumentException("Idempotency-Key must be 1-64 characters");
        }
        if (idempotencyKey.trim().isEmpty()) {
            throw new IllegalArgumentException("Idempotency-Key must not be blank");
        }
        for (int i = 0; i < idempotencyKey.length(); i++) {
            char character = idempotencyKey.charAt(i);
            if (character < 0x20 || character > 0x7E) {
                throw new IllegalArgumentException(
                        "Idempotency-Key must contain printable characters only");
            }
        }
    }

    private static boolean samePayload(Transfer transfer, Long fromUserId, Long toUserId,
                                       BigDecimal amount) {
        return Objects.equals(transfer.getFromUserId(), fromUserId)
                && Objects.equals(transfer.getToUserId(), toUserId)
                && transfer.getAmount() != null
                && transfer.getAmount().compareTo(amount) == 0;
    }
}
