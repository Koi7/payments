package com.example.banking.integration;

import com.example.banking.support.AbstractIntegrationTest;
import com.example.banking.support.TestTokenFactory;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.sql.Date;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Опциональная проверка производительности: 10 000 пользователей,
 * фильтрованная первая страница, p95 &lt; 1 с.
 *
 * <p>Запуск: {@code ./mvnw -Pperformance -Dit.test=SearchPerformanceIT verify}.</p>
 */
@Tag("performance")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class SearchPerformanceIT extends AbstractIntegrationTest {

    private static final int USER_COUNT = 10_000;
    private static final int MEASURED_REQUESTS = 30;
    private static final String PASSWORD_HASH =
            "$2a$10$Hug24huN6MBcyc0jRNhmMOHpOF1Bk3lTyU7z6TA33fx6iUOfm5QFu";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private TestTokenFactory tokenFactory;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private final String prefix = "Perf" + UUID.randomUUID().toString()
            .replace("-", "").substring(0, 8);

    @BeforeAll
    void seedUsers() {
        List<Object[]> users = new ArrayList<>(USER_COUNT);
        for (int i = 0; i < USER_COUNT; i++) {
            users.add(new Object[]{
                    prefix + String.format("%05d", i),
                    Date.valueOf(LocalDate.of(1950, 1, 1).plusDays(i % 20_000)),
                    PASSWORD_HASH
            });
        }
        jdbcTemplate.batchUpdate(
                "insert into users(name, date_of_birth, password_hash) values (?, ?, ?)", users);

        List<Long> userIds = jdbcTemplate.queryForList(
                "select id from users where name like ? order by id", Long.class, prefix + "%");
        assertThat(userIds).hasSize(USER_COUNT);

        List<Object[]> emails = new ArrayList<>(USER_COUNT);
        List<Object[]> phones = new ArrayList<>(USER_COUNT);
        for (int i = 0; i < USER_COUNT; i++) {
            emails.add(new Object[]{
                    userIds.get(i),
                    "perf-" + prefix.toLowerCase() + "-" + i + "@example.com"
            });
            phones.add(new Object[]{
                    userIds.get(i),
                    "79" + String.format("%09d", 100_000_000 + i)
            });
        }
        jdbcTemplate.batchUpdate(
                "insert into email_data(user_id, email) values (?, ?)", emails);
        jdbcTemplate.batchUpdate(
                "insert into phone_data(user_id, phone) values (?, ?)", phones);
    }

    @AfterAll
    void removeSeedUsers() {
        jdbcTemplate.update("delete from users where name like ?", prefix + "%");
    }

    @Test
    void filteredFirstPageP95StaysBelowOneSecond() throws Exception {
        String token = tokenFactory.bearerTokenFor(1L);
        String namePrefix = prefix + "0";

        long[] samples = new long[MEASURED_REQUESTS];
        for (int i = 0; i < samples.length; i++) {
            long startedAt = System.nanoTime();
            MvcResult result = mockMvc.perform(get("/api/v1/users")
                            .header("Authorization", token)
                            .param("name", namePrefix)
                            .param("dateOfBirth", "1950-01-01")
                            .param("size", "20"))
                    .andExpect(status().isOk())
                    .andReturn();
            samples[i] = System.nanoTime() - startedAt;

            if (i == 0) {
                assertThat(objectMapper.readTree(result.getResponse().getContentAsString())
                        .get("content").size()).isEqualTo(20);
            }
        }

        Arrays.sort(samples);
        int p95Index = (int) Math.ceil(samples.length * 0.95) - 1;
        long p95Nanos = samples[p95Index];

        assertThat(p95Nanos)
                .as("p95 filtered first-page search time")
                .isLessThan(TimeUnit.SECONDS.toNanos(1));
    }
}
