package com.example.banking.integration;

import com.example.banking.dao.entity.Account;
import com.example.banking.dao.entity.User;
import com.example.banking.dao.repository.AccountRepository;
import com.example.banking.support.AbstractIntegrationTest;
import com.example.banking.support.TestDataFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.TestPropertySource;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

/**
 * Проверяет подключение планировщика с укороченным интервалом. Планировщик
 * включён только для этого контекста; профиль тестов по умолчанию его
 * отключает.
 */
@TestPropertySource(properties = {
        "app.accrual.enabled=true",
        "app.accrual.interval-ms=200"
})
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class AccrualSchedulerIT extends AbstractIntegrationTest {

    @Autowired
    private AccountRepository accountRepository;

    @Autowired
    private TestDataFactory dataFactory;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private TaskScheduler taskScheduler;

    private final String run = UUID.randomUUID().toString().substring(0, 8);

    @AfterAll
    void stopSchedulerAndResetSeedBalances() throws InterruptedException {
        if (taskScheduler instanceof ThreadPoolTaskScheduler) {
            ThreadPoolTaskScheduler threadPoolTaskScheduler =
                    (ThreadPoolTaskScheduler) taskScheduler;
            threadPoolTaskScheduler.shutdown();
            threadPoolTaskScheduler.getScheduledThreadPoolExecutor()
                    .awaitTermination(5, TimeUnit.SECONDS);
        }
        jdbcTemplate.update(
                "update accounts set balance = initial_deposit where user_id in (1, 2, 3, 4)");
    }

    @Test
    void schedulerAccruesBalancesAutomaticallyAtTheConfiguredInterval() {
        User user = dataFactory.createUserWithoutAccount(
                "AccrualScheduler" + run, LocalDate.of(1990, 1, 1));
        Account account = dataFactory.createAccount(
                user.getId(), new BigDecimal("100.00"), new BigDecimal("100.00"));

        await().atMost(Duration.ofSeconds(10))
                .pollInterval(Duration.ofMillis(100))
                .untilAsserted(() -> assertThat(balanceOf(account))
                        .isGreaterThanOrEqualTo(new BigDecimal("110.00")));

        assertThat(balanceOf(account))
                .isLessThanOrEqualTo(new BigDecimal("207.00"));
    }

    private BigDecimal balanceOf(Account account) {
        return accountRepository.findById(account.getId())
                .orElseThrow()
                .getBalance();
    }
}
