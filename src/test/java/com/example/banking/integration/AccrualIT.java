package com.example.banking.integration;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.example.banking.dao.entity.Account;
import com.example.banking.dao.entity.User;
import com.example.banking.dao.repository.AccountRepository;
import com.example.banking.service.AccrualOutcome;
import com.example.banking.service.AccrualService;
import com.example.banking.service.AccrualSummary;
import com.example.banking.service.BalanceGrowthCalculator;
import com.example.banking.support.AbstractIntegrationTest;
import com.example.banking.support.TestDataFactory;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.mock.mockito.SpyBean;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;

class AccrualIT extends AbstractIntegrationTest {

    private static final BigDecimal SENTINEL_INITIAL_DEPOSIT = new BigDecimal("777.77");

    @Autowired
    private AccrualService accrualService;

    @Autowired
    private AccountRepository accountRepository;

    @Autowired
    private TestDataFactory dataFactory;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @SpyBean
    private BalanceGrowthCalculator calculator;

    private final String run = UUID.randomUUID().toString().substring(0, 8);

    @BeforeEach
    @AfterEach
    void resetSeedBalances() {
        jdbcTemplate.update(
                "update accounts set balance = initial_deposit where user_id in (1, 2, 3, 4)");
    }

    @Test
    void balanceGrowsTenPercentPerCycleAndStopsAtTwoHundredSevenPercent() {
        Account account = createAccount("AccrualGrowth" + run, "100.00", "100.00");

        accrualService.runCycle();
        assertThat(balanceOf(account)).isEqualByComparingTo("110.00");

        accrualService.runCycle();
        assertThat(balanceOf(account)).isEqualByComparingTo("121.00");

        for (int i = 0; i < 100; i++) {
            accrualService.runCycle();
        }
        assertThat(balanceOf(account)).isEqualByComparingTo("207.00");
    }

    @Test
    void balancesAtOrAboveCapAreNotReducedAndCycleSummaryIsLogged() {
        Account aboveCap = createAccount("AccrualAbove" + run, "250.00", "100.00");
        Account exactlyAtCap = createAccount("AccrualAtCap" + run, "207.00", "100.00");

        Logger accrualLogger = (Logger) LoggerFactory.getLogger(AccrualService.class);
        ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.start();
        accrualLogger.addAppender(appender);

        AccrualSummary summary;
        try {
            summary = accrualService.runCycle();
        } finally {
            accrualLogger.detachAppender(appender);
        }

        assertThat(balanceOf(aboveCap)).isEqualByComparingTo("250.00");
        assertThat(balanceOf(exactlyAtCap)).isEqualByComparingTo("207.00");
        assertThat(summary.getProcessed()).isGreaterThanOrEqualTo(2);
        assertThat(summary.getAtCap()).isGreaterThanOrEqualTo(2);
        assertThat(summary.getFailed()).isZero();
        assertThat(summary.getDurationMs()).isGreaterThanOrEqualTo(0);

        assertThat(appender.list)
                .extracting(ILoggingEvent::getFormattedMessage)
                .anyMatch(message -> message.startsWith("Цикл начисления")
                        && message.contains("processed=")
                        && message.contains("changed=")
                        && message.contains("atCap=")
                        && message.contains("failed=")
                        && message.contains("durationMs=")
                        && message.contains("traceId="));
    }

    @Test
    void zeroBalancesStayZero() {
        Account zeroWithDeposit = createAccount("AccrualZero" + run, "0.00", "100.00");
        Account zeroWithZeroDeposit = createAccount("AccrualZeroCap" + run, "0.00", "0.00");

        accrualService.runCycle();

        assertThat(balanceOf(zeroWithDeposit)).isEqualByComparingTo("0.00");
        assertThat(balanceOf(zeroWithZeroDeposit)).isEqualByComparingTo("0.00");
    }

    @Test
    void unknownAccountIsSkipped() {
        assertThat(accrualService.processAccount(Long.MAX_VALUE))
                .isEqualTo(AccrualOutcome.SKIPPED);
    }

    @Test
    void failureOnOneAccountDoesNotStopTheRestOfTheCycle() {
        Account failing = createAccount("AccrualFail" + run, "100.00", "777.77");
        Account healthy = createAccount("AccrualHealthy" + run, "100.00", "100.00");

        doAnswer(invocation -> {
            BigDecimal initialDeposit = invocation.getArgument(1);
            if (initialDeposit.compareTo(SENTINEL_INITIAL_DEPOSIT) == 0) {
                throw new IllegalStateException("simulated accrual failure");
            }
            return invocation.callRealMethod();
        }).when(calculator).calculate(any(BigDecimal.class), any(BigDecimal.class));

        AccrualSummary summary = accrualService.runCycle();

        assertThat(summary.getFailed()).isGreaterThanOrEqualTo(1);
        assertThat(summary.getChanged()).isGreaterThanOrEqualTo(1);
        assertThat(balanceOf(failing)).isEqualByComparingTo("100.00");
        assertThat(balanceOf(healthy)).isEqualByComparingTo("110.00");
    }

    private Account createAccount(String name, String balance, String initialDeposit) {
        User user = dataFactory.createUserWithoutAccount(name, LocalDate.of(1990, 1, 1));
        return dataFactory.createAccount(user.getId(),
                new BigDecimal(balance), new BigDecimal(initialDeposit));
    }

    private BigDecimal balanceOf(Account account) {
        return accountRepository.findById(account.getId())
                .orElseThrow()
                .getBalance();
    }
}
