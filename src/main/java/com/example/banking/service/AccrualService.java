package com.example.banking.service;

import com.example.banking.dao.entity.Account;
import com.example.banking.dao.repository.AccountRepository;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.TimeUnit;

/**
 * Применяет правило периодического роста баланса по каждому счёту.
 *
 * <p>Счета читаются по возрастанию id (keyset-пагинация без {@code OFFSET}).
 * Каждый счёт обрабатывается в собственной транзакции {@code REQUIRES_NEW}
 * под пессимистической блокировкой строки, поэтому ошибка на одной строке
 * откатывает только её и цикл продолжается. Задание рассчитано на один
 * экземпляр: пересечение запусков предотвращает стандартный однопоточный
 * планировщик Spring, а не распределённая блокировка.</p>
 */
@Service
public class AccrualService {

    private static final Logger log = LoggerFactory.getLogger(AccrualService.class);
    static final int BATCH_SIZE = 500;

    private final AccountRepository accountRepository;
    private final BalanceGrowthCalculator calculator;
    private final TransactionTemplate transactionTemplate;
    private final Counter processedCounter;
    private final Counter changedCounter;
    private final Counter atCapCounter;
    private final Counter skippedCounter;
    private final Counter failedCounter;
    private final Timer cycleTimer;

    public AccrualService(AccountRepository accountRepository,
                          BalanceGrowthCalculator calculator,
                          PlatformTransactionManager transactionManager,
                          MeterRegistry meterRegistry) {
        this.accountRepository = accountRepository;
        this.calculator = calculator;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
        this.transactionTemplate.setPropagationBehavior(
                TransactionDefinition.PROPAGATION_REQUIRES_NEW);

        this.processedCounter = accrualCounter(meterRegistry, "processed");
        this.changedCounter = accrualCounter(meterRegistry, "changed");
        this.atCapCounter = accrualCounter(meterRegistry, "at_cap");
        this.skippedCounter = accrualCounter(meterRegistry, "skipped");
        this.failedCounter = accrualCounter(meterRegistry, "failed");
        this.cycleTimer = Timer.builder("banking.accrual.duration")
                .description("Duration of one accrual cycle")
                .register(meterRegistry);
    }

    /**
     * Выполняет полный цикл по всем счетам и возвращает его сводку.
     * Ошибка отдельного счёта не приводит к исключению: такие ошибки
     * учитываются и логируются, а остальные счета продолжают обрабатываться.
     */
    public AccrualSummary runCycle() {
        long startedAt = System.nanoTime();
        int processed = 0;
        int changed = 0;
        int atCap = 0;
        int unchanged = 0;
        int skipped = 0;
        int failed = 0;
        long lastId = 0L;

        while (true) {
            List<Long> accountIds = accountRepository.findIdsAfter(
                    lastId, PageRequest.of(0, BATCH_SIZE));
            if (accountIds.isEmpty()) {
                break;
            }

            for (Long accountId : accountIds) {
                lastId = accountId;
                processed++;
                try {
                    AccrualOutcome outcome = processAccount(accountId);
                    switch (outcome) {
                        case CHANGED:
                            changed++;
                            break;
                        case AT_CAP:
                            atCap++;
                            break;
                        case UNCHANGED:
                            unchanged++;
                            break;
                        case SKIPPED:
                        default:
                            skipped++;
                            break;
                    }
                } catch (RuntimeException ex) {
                    failed++;
                    log.error("Ошибка начисления для accountId={}", accountId, ex);
                }
            }

            if (accountIds.size() < BATCH_SIZE) {
                break;
            }
        }

        long durationMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedAt);
        AccrualSummary summary = AccrualSummary.builder()
                .processed(processed)
                .changed(changed)
                .atCap(atCap)
                .unchanged(unchanged)
                .skipped(skipped)
                .failed(failed)
                .durationMs(durationMs)
                .build();

        processedCounter.increment(processed);
        changedCounter.increment(changed);
        atCapCounter.increment(atCap);
        skippedCounter.increment(skipped);
        failedCounter.increment(failed);
        cycleTimer.record(durationMs, TimeUnit.MILLISECONDS);

        String traceId = MDC.get("traceId");
        log.info("Цикл начисления: processed={} changed={} atCap={} unchanged={} skipped={} "
                        + "failed={} durationMs={} traceId={}",
                processed, changed, atCap, unchanged, skipped, failed, durationMs,
                traceId == null ? "none" : traceId);

        return summary;
    }

    /**
     * Обрабатывает один счёт в новой транзакции. Возвращает
     * {@link AccrualOutcome#SKIPPED}, если счёт исчез между
     * keyset-сканированием и блокировкой.
     */
    public AccrualOutcome processAccount(Long accountId) {
        AccrualOutcome outcome = transactionTemplate.execute(
                status -> accrueAccount(accountId));
        return outcome == null ? AccrualOutcome.SKIPPED : outcome;
    }

    private AccrualOutcome accrueAccount(Long accountId) {
        Optional<Account> found = accountRepository.findByIdForUpdate(accountId);
        if (!found.isPresent()) {
            return AccrualOutcome.SKIPPED;
        }

        Account account = found.get();
        BigDecimal currentBalance = account.getBalance();
        BigDecimal nextBalance = calculator.calculate(
                currentBalance, account.getInitialDeposit());

        if (nextBalance.compareTo(currentBalance) > 0) {
            account.setBalance(nextBalance);
            accountRepository.save(account);
            return AccrualOutcome.CHANGED;
        }

        BigDecimal cap = calculator.capFor(account.getInitialDeposit());
        return currentBalance.compareTo(cap) >= 0
                ? AccrualOutcome.AT_CAP
                : AccrualOutcome.UNCHANGED;
    }

    private static Counter accrualCounter(MeterRegistry registry, String outcome) {
        return Counter.builder("banking.accrual.accounts")
                .description("Accounts handled by the accrual job")
                .tag("outcome", outcome)
                .register(registry);
    }
}
