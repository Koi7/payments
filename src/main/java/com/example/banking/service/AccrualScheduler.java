package com.example.banking.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Планировщик задания начисления процентов в одном экземпляре приложения.
 *
 * <p>Распределённая блокировка не используется: задание рассчитано на один
 * экземпляр приложения, а стандартный планировщик Spring выполняет задачи
 * с фиксированной частотой в одном потоке, поэтому запуски не пересекаются.</p>
 */
@Component
@ConditionalOnProperty(name = "app.accrual.enabled", havingValue = "true",
        matchIfMissing = true)
public class AccrualScheduler {

    private static final Logger log = LoggerFactory.getLogger(AccrualScheduler.class);

    private final AccrualService accrualService;

    public AccrualScheduler(AccrualService accrualService) {
        this.accrualService = accrualService;
    }

    @Scheduled(fixedRateString = "${app.accrual.interval-ms:30000}")
    public void accrue() {
        try {
            accrualService.runCycle();
        } catch (RuntimeException ex) {
            log.error("Цикл начисления прерван непредвиденной ошибкой", ex);
        }
    }
}
