package com.example.banking.integration;

import com.example.banking.config.AppProperties;
import com.example.banking.security.JwtService;
import com.example.banking.support.AbstractIntegrationTest;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItems;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AuthAndProfileIT extends AbstractIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private AppProperties appProperties;

    @Test
    void emailLoginReturnsTokenAndOwnProfileWithBalance() throws Exception {
        String token = login("alice@example.com", "Password123!");

        mockMvc.perform(get("/api/v1/users/me")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.name").value("Alice Ivanova"))
                .andExpect(jsonPath("$.dateOfBirth").value("01.05.1990"))
                .andExpect(jsonPath("$.emails[*].email",
                        hasItems("alice@example.com", "alice.work@example.com")))
                .andExpect(jsonPath("$.phones[*].phone",
                        hasItems("79001112233", "79001112244")))
                .andExpect(jsonPath("$.balance").value(1000.00))
                .andExpect(jsonPath("$.passwordHash").doesNotExist())
                .andExpect(jsonPath("$.password").doesNotExist());
    }

    @Test
    void phoneLoginAcceptsFormattedPhoneAndResolvesTheSameUser() throws Exception {
        String token = login("+7 (900) 111-22-33", "Password123!");

        mockMvc.perform(get("/api/v1/users/me")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.balance").value(1000.00));
    }

    @Test
    void balanceIsVisibleOnlyToTheOwner() throws Exception {
        String bobToken = login("bob@example.com", "Password123!");
        String aliceToken = login("alice@example.com", "Password123!");

        mockMvc.perform(get("/api/v1/users/me")
                        .header("Authorization", "Bearer " + bobToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(2))
                .andExpect(jsonPath("$.balance").value(500.00));

        mockMvc.perform(get("/api/v1/users/2")
                        .header("Authorization", "Bearer " + aliceToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Bob Petrov"))
                .andExpect(jsonPath("$.dateOfBirth").value("12.11.1985"))
                .andExpect(jsonPath("$.balance").doesNotExist())
                .andExpect(jsonPath("$.passwordHash").doesNotExist());

        mockMvc.perform(get("/api/v1/users/1")
                        .header("Authorization", "Bearer " + aliceToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Alice Ivanova"))
                .andExpect(jsonPath("$.balance").doesNotExist());
    }

    @Test
    void wrongPasswordAndUnknownLoginReturnTheSameFailure() throws Exception {
        MvcResult wrongPassword = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginJson("alice@example.com", "WrongPass123!")))
                .andExpect(status().isUnauthorized())
                .andReturn();

        MvcResult unknownLogin = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginJson("nobody@example.com", "WrongPass123!")))
                .andExpect(status().isUnauthorized())
                .andReturn();

        JsonNode wrongBody = objectMapper.readTree(wrongPassword.getResponse().getContentAsString());
        JsonNode unknownBody = objectMapper.readTree(unknownLogin.getResponse().getContentAsString());

        assertThat(wrongBody.get("code").asText()).isEqualTo("INVALID_CREDENTIALS");
        assertThat(unknownBody.get("code").asText()).isEqualTo("INVALID_CREDENTIALS");
        assertThat(unknownBody.get("message").asText())
                .isEqualTo(wrongBody.get("message").asText());
    }

    @Test
    void missingInvalidAndExpiredTokensAreRejected() throws Exception {
        mockMvc.perform(get("/api/v1/users/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));

        mockMvc.perform(get("/api/v1/users/me")
                        .header("Authorization", "Bearer not-a-token"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));

        JwtService pastService = new JwtService(appProperties,
                Clock.fixed(Instant.now().minus(2, ChronoUnit.DAYS), ZoneOffset.UTC));
        String expired = pastService.issueToken(1L);

        mockMvc.perform(get("/api/v1/users/me")
                        .header("Authorization", "Bearer " + expired))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    void unknownPublicUserReturnsNotFound() throws Exception {
        String token = login("alice@example.com", "Password123!");

        mockMvc.perform(get("/api/v1/users/999999")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }

    @Test
    void loginValidationAndPathValidationReturnBadRequest() throws Exception {
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"login\":\"\",\"password\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.fieldErrors").isNotEmpty());

        String token = login("alice@example.com", "Password123!");
        mockMvc.perform(get("/api/v1/users/0")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }

    private String login(String login, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginJson(login, password)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.expiresInSeconds").value(86400))
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString())
                .get("accessToken")
                .asText();
    }

    private String loginJson(String login, String password) throws Exception {
        return objectMapper.writeValueAsString(Map.of("login", login, "password", password));
    }
}
