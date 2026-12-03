package com.example.banking.integration;

import com.example.banking.config.AppProperties;
import com.example.banking.dao.entity.EmailData;
import com.example.banking.dao.entity.User;
import com.example.banking.dao.repository.AccountRepository;
import com.example.banking.dao.repository.EmailDataRepository;
import com.example.banking.dao.repository.PhoneDataRepository;
import com.example.banking.dao.repository.UserRepository;
import com.example.banking.support.AbstractIntegrationTest;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cache.CacheManager;
import org.springframework.cache.support.NoOpCacheManager;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

class ContextLoadsIT extends AbstractIntegrationTest {

    private static final List<String> SEED_EMAILS = List.of(
            "alice@example.com",
            "bob@example.com",
            "carol@example.com",
            "dave@example.com");

    @Autowired
    private Flyway flyway;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private AccountRepository accountRepository;

    @Autowired
    private EmailDataRepository emailDataRepository;

    @Autowired
    private PhoneDataRepository phoneDataRepository;

    @Autowired
    private AppProperties appProperties;

    @Autowired
    private CacheManager cacheManager;

    @Test
    void flywayMigrationsAndSeedDataAreApplied() {
        assertThat(flyway.info().applied()).hasSizeGreaterThanOrEqualTo(2);
        assertThat(flyway.info().pending()).isEmpty();
        assertThat(flyway.info().current().getVersion().getVersion()).isEqualTo("2");

        Set<Long> seedUserIds = SEED_EMAILS.stream()
                .map(email -> emailDataRepository.findByEmail(email).orElseThrow())
                .map(EmailData::getUserId)
                .collect(Collectors.toSet());

        assertThat(seedUserIds).hasSize(4);

        for (Long userId : seedUserIds) {
            User user = userRepository.findById(userId).orElseThrow();
            assertThat(user.getName()).isNotBlank();
            assertThat(user.getDateOfBirth()).isBefore(LocalDate.now());
            assertThat(user.getPasswordHash()).startsWith("$2");
        }

        Map<Long, Long> accountsBySeedUser = accountRepository.findAll().stream()
                .filter(account -> seedUserIds.contains(account.getUserId()))
                .collect(Collectors.groupingBy(account -> account.getUserId(), Collectors.counting()));

        assertThat(accountsBySeedUser).hasSize(4);
        assertThat(accountsBySeedUser.values()).allMatch(count -> count == 1L);

        Long aliceId = emailDataRepository.findByEmail("alice@example.com")
                .orElseThrow()
                .getUserId();
        assertThat(emailDataRepository.findByUserIdOrderById(aliceId)).hasSize(2);
        assertThat(phoneDataRepository.findByUserIdOrderById(aliceId)).hasSize(2);
    }

    @Test
    void testProfileDisablesAccrualAndCache() {
        assertThat(appProperties.getAccrual().isEnabled()).isFalse();
        assertThat(appProperties.getCache().getPublicUserTtlSeconds()).isEqualTo(60);
        assertThat(cacheManager).isInstanceOf(NoOpCacheManager.class);
    }
}
