package com.example.banking.integration;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.example.banking.dao.entity.User;
import com.example.banking.service.AccrualService;
import com.example.banking.support.AbstractIntegrationTest;
import com.example.banking.support.TestDataFactory;
import com.example.banking.support.TestTokenFactory;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class LoggingIT extends AbstractIntegrationTest {

    private static final String PASSWORD = "Password123!";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private TestDataFactory dataFactory;

    @Autowired
    private TestTokenFactory tokenFactory;

    @Autowired
    private AccrualService accrualService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private final String run = UUID.randomUUID().toString().substring(0, 8);

    @BeforeEach
    @AfterEach
    void resetSeedBalances() {
        jdbcTemplate.update(
                "update accounts set balance = initial_deposit where user_id in (1, 2, 3, 4)");
    }

    @Test
    void logsCorrelationIdWithoutPasswordsTokensOrFullContactPii() throws Exception {
        Logger root = (Logger) LoggerFactory.getLogger(Logger.ROOT_LOGGER_NAME);
        ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.start();
        root.addAppender(appender);

        String token;
        String contactPhone = dataFactory.uniquePhone();
        try {
            String loginRequestId = "logging-login-" + run;
            MvcResult login = mockMvc.perform(post("/api/v1/auth/login")
                            .header("X-Request-Id", loginRequestId)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"login\":\"alice@example.com\",\"password\":\"" + PASSWORD + "\"}"))
                    .andExpect(status().isOk())
                    .andReturn();
            token = objectMapper.readTree(login.getResponse().getContentAsString())
                    .get("accessToken").asText();
            assertThat(login.getResponse().getHeader("X-Request-Id"))
                    .isEqualTo(loginRequestId);

            mockMvc.perform(post("/api/v1/auth/login")
                            .header("X-Request-Id", "logging-failure-" + run)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"login\":\"alice@example.com\",\"password\":\"WrongPassword123!\"}"))
                    .andExpect(status().isUnauthorized());

            User sender = dataFactory.createUser(
                    "LoggingSender" + run, LocalDate.of(1990, 1, 1));
            User recipient = dataFactory.createUser(
                    "LoggingRecipient" + run, LocalDate.of(1990, 1, 1));
            mockMvc.perform(post("/api/v1/transfers")
                            .header("Authorization", tokenFactory.bearerTokenFor(sender.getId()))
                            .header("X-Request-Id", "logging-transfer-" + run)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"toUserId\":" + recipient.getId() + ",\"amount\":10.00}"))
                    .andExpect(status().isCreated());

            mockMvc.perform(post("/api/v1/users/me/phones")
                            .header("Authorization", tokenFactory.bearerTokenFor(sender.getId()))
                            .header("X-Request-Id", "logging-contact-" + run)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"phone\":\"" + contactPhone + "\"}"))
                    .andExpect(status().isCreated());

            accrualService.runCycle();
        } finally {
            root.detachAppender(appender);
        }

        List<ILoggingEvent> events = appender.list;
        List<String> messages = events.stream()
                .map(ILoggingEvent::getFormattedMessage)
                .collect(Collectors.toList());

        assertThat(messages).anyMatch(message -> message.contains("Успешный вход"));
        assertThat(messages).anyMatch(message -> message.contains("Неудачный вход"));
        assertThat(messages).anyMatch(message -> message.contains("Перевод выполнен"));
        assertThat(messages).anyMatch(message -> message.contains("Телефон добавлен"));
        assertThat(messages).anyMatch(message -> message.contains("Цикл начисления"));

        assertThat(events).anySatisfy(event -> {
            assertThat(event.getFormattedMessage())
                    .contains("HTTP POST /api/v1/auth/login");
            assertThat(event.getMDCPropertyMap())
                    .containsEntry("traceId", "logging-login-" + run);
        });

        assertThat(messages).noneMatch(message -> message.contains(PASSWORD));
        assertThat(messages).noneMatch(message -> message.contains("WrongPassword123!"));
        assertThat(messages).noneMatch(message -> message.contains(token));
        assertThat(messages).noneMatch(message -> message.contains("alice@example.com"));
        assertThat(messages).noneMatch(message -> message.contains(contactPhone));
    }
}
