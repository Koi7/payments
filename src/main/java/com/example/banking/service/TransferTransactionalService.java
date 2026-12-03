package com.example.banking.service;

import com.example.banking.dao.entity.Account;
import com.example.banking.dao.entity.Transfer;
import com.example.banking.dao.repository.AccountRepository;
import com.example.banking.dao.repository.TransferRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;

@Service
public class TransferTransactionalService {

    private static final BigDecimal MAX_AMOUNT = new BigDecimal("1000000000.00");
    private static final BigDecimal MIN_AMOUNT = new BigDecimal("0.01");

    private final AccountRepository accountRepository;
    private final TransferRepository transferRepository;

    public TransferTransactionalService(AccountRepository accountRepository,
                                        TransferRepository transferRepository) {
        this.accountRepository = accountRepository;
        this.transferRepository = transferRepository;
    }

    @Transactional
    public Transfer execute(Long fromUserId, Long toUserId, BigDecimal amount,
                            String idempotencyKey) {
        if (fromUserId == null || toUserId == null) {
            throw new IllegalArgumentException("Both user ids are required");
        }
        if (fromUserId.equals(toUserId)) {
            throw new SelfTransferException();
        }
        BigDecimal normalizedAmount = normalizeAmount(amount);

        Long firstUserId = Math.min(fromUserId, toUserId);
        Long secondUserId = Math.max(fromUserId, toUserId);

        Account firstAccount = accountRepository.findByUserIdForUpdate(firstUserId).orElse(null);
        Account secondAccount = accountRepository.findByUserIdForUpdate(secondUserId).orElse(null);

        Account sender = fromUserId.equals(firstUserId) ? firstAccount : secondAccount;
        Account recipient = fromUserId.equals(firstUserId) ? secondAccount : firstAccount;

        if (recipient == null) {
            throw new RecipientNotFoundException();
        }
        if (sender == null) {
            throw new IllegalStateException("Sender account not found: " + fromUserId);
        }
        if (sender.getBalance().compareTo(normalizedAmount) < 0) {
            throw new InsufficientFundsException();
        }

        sender.setBalance(sender.getBalance().subtract(normalizedAmount));
        recipient.setBalance(recipient.getBalance().add(normalizedAmount));

        Transfer transfer = new Transfer();
        transfer.setFromUserId(fromUserId);
        transfer.setToUserId(toUserId);
        transfer.setAmount(normalizedAmount);
        transfer.setIdempotencyKey(idempotencyKey);
        return transferRepository.saveAndFlush(transfer);
    }

    private static BigDecimal normalizeAmount(BigDecimal amount) {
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
        return amount.setScale(2, RoundingMode.UNNECESSARY);
    }
}
