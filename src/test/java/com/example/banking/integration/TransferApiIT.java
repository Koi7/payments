package com.example.banking.integration;

import com.example.banking.dao.entity.Transfer;
import com.example.banking.dao.repository.AccountRepository;
import com.example.banking.dao.repository.TransferRepository;
import com.example.banking.support.AbstractIntegrationTest;
import com.example.banking.support.TestTokenFactory;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class TransferApiIT extends AbstractIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private TestTokenFactory tokenFactory;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private AccountRepository accountRepository;

    @Autowired
    private TransferRepository transferRepository;

    @BeforeEach
    @AfterEach
    void resetSeedUsers() {
        jdbcTemplate.update("delete from transfers where from_user_id in (1, 2) or to_user_id in (1, 2)");
        jdbcTemplate.update("update accounts set balance = initial_deposit where user_id in (1, 2)");
    }

    @Test
    void successfulTransferMovesMoneyAndWritesAuditRow() throws Exception {
        String key = "success-" + UUID.randomUUID();

        MvcResult result = mockMvc.perform(transferRequest(
                        tokenFactory.bearerTokenFor(1L), 2L, "250.00", key))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.fromUserId").value(1))
                .andExpect(jsonPath("$.toUserId").value(2))
                .andExpect(jsonPath("$.amount").value(250.00))
                .andExpect(jsonPath("$.createdAt").isNotEmpty())
                .andExpect(jsonPath("$.replayed").value(false))
                .andReturn();

        long transferId = objectMapper.readTree(result.getResponse().getContentAsString())
                .get("id").asLong();

        assertThat(balance(1L)).isEqualByComparingTo(new BigDecimal("750.00"));
        assertThat(balance(2L)).isEqualByComparingTo(new BigDecimal("750.00"));
        assertThat(transferRepository.findByIdempotencyKey(key))
                .get()
                .extracting(Transfer::getId)
                .isEqualTo(transferId);
    }

    @Test
    void tenIdenticalTransfersWithoutKeyAreTenDistinctOperations() throws Exception {
        Set<Long> ids = new HashSet<>();
        for (int i = 0; i < 10; i++) {
            MvcResult result = mockMvc.perform(transferRequest(
                            tokenFactory.bearerTokenFor(1L), 2L, "10.00", null))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.replayed").value(false))
                    .andReturn();
            ids.add(objectMapper.readTree(result.getResponse().getContentAsString())
                    .get("id").asLong());
        }

        assertThat(ids).hasSize(10);
        assertThat(balance(1L)).isEqualByComparingTo(new BigDecimal("900.00"));
        assertThat(balance(2L)).isEqualByComparingTo(new BigDecimal("600.00"));

        List<Transfer> transfers = transferRepository.findByFromUserIdOrderByIdAsc(1L);
        assertThat(transfers).hasSize(10);
        assertThat(transfers).allMatch(transfer -> transfer.getIdempotencyKey() == null);
    }

    @Test
    void sameKeyReplaysAndSameKeyDifferentPayloadConflicts() throws Exception {
        String key = "replay-" + UUID.randomUUID();

        MvcResult first = mockMvc.perform(transferRequest(
                        tokenFactory.bearerTokenFor(1L), 2L, "250.00", key))
                .andExpect(status().isCreated())
                .andReturn();
        long originalId = objectMapper.readTree(first.getResponse().getContentAsString())
                .get("id").asLong();
        assertThat(balance(1L)).isEqualByComparingTo(new BigDecimal("750.00"));
        assertThat(balance(2L)).isEqualByComparingTo(new BigDecimal("750.00"));

        MvcResult replay = mockMvc.perform(transferRequest(
                        tokenFactory.bearerTokenFor(1L), 2L, "250.00", key))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.replayed").value(true))
                .andReturn();

        assertThat(objectMapper.readTree(replay.getResponse().getContentAsString())
                .get("id").asLong()).isEqualTo(originalId);
        assertThat(balance(1L)).isEqualByComparingTo(new BigDecimal("750.00"));
        assertThat(balance(2L)).isEqualByComparingTo(new BigDecimal("750.00"));

        mockMvc.perform(transferRequest(
                        tokenFactory.bearerTokenFor(1L), 2L, "251.00", key))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("IDEMPOTENCY_KEY_REUSED"));

        assertThat(balance(1L)).isEqualByComparingTo(new BigDecimal("750.00"));
        assertThat(balance(2L)).isEqualByComparingTo(new BigDecimal("750.00"));
    }

    @Test
    void rejectionStatusesAndErrorCodesMatchTheContract() throws Exception {
        String alice = tokenFactory.bearerTokenFor(1L);
        String bob = tokenFactory.bearerTokenFor(2L);

        mockMvc.perform(transferRequest(alice, 2L, "0.00", null))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
        mockMvc.perform(transferRequest(alice, 2L, "-1.00", null))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
        mockMvc.perform(transferRequest(alice, 2L, "10.001", null))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
        mockMvc.perform(transferRequest(alice, 2L, "1000000000.01", null))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
        mockMvc.perform(transferRequest(alice, 1L, "10.00", null))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("SELF_TRANSFER"));
        mockMvc.perform(transferRequest(alice, 999999L, "10.00", null))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("RECIPIENT_NOT_FOUND"));
        mockMvc.perform(transferRequest(bob, 1L, "999999.00", null))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INSUFFICIENT_FUNDS"));

        Map<String, Object> missingRecipient = new HashMap<>();
        missingRecipient.put("amount", new BigDecimal("10.00"));
        mockMvc.perform(post("/api/v1/transfers")
                        .header("Authorization", alice)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(missingRecipient)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

        mockMvc.perform(post("/api/v1/transfers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "toUserId", 2, "amount", new BigDecimal("10.00")))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));

        assertThat(balance(1L)).isEqualByComparingTo(new BigDecimal("1000.00"));
        assertThat(balance(2L)).isEqualByComparingTo(new BigDecimal("500.00"));
    }

    @Test
    void senderIsAlwaysTakenFromTheToken() throws Exception {
        Map<String, Object> body = new HashMap<>();
        body.put("fromUserId", 2);
        body.put("toUserId", 2);
        body.put("amount", new BigDecimal("10.00"));

        mockMvc.perform(post("/api/v1/transfers")
                        .header("Authorization", tokenFactory.bearerTokenFor(1L))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.fromUserId").value(1))
                .andExpect(jsonPath("$.toUserId").value(2));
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

    private BigDecimal balance(Long userId) {
        return accountRepository.findByUserId(userId).orElseThrow().getBalance();
    }
}
