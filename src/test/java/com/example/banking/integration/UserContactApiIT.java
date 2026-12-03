package com.example.banking.integration;

import com.example.banking.dao.entity.EmailData;
import com.example.banking.dao.entity.PhoneData;
import com.example.banking.dao.entity.User;
import com.example.banking.dao.repository.EmailDataRepository;
import com.example.banking.dao.repository.PhoneDataRepository;
import com.example.banking.support.AbstractIntegrationTest;
import com.example.banking.support.TestDataFactory;
import com.example.banking.support.TestTokenFactory;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class UserContactApiIT extends AbstractIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private TestDataFactory dataFactory;

    @Autowired
    private TestTokenFactory tokenFactory;

    @Autowired
    private EmailDataRepository emailDataRepository;

    @Autowired
    private PhoneDataRepository phoneDataRepository;

    private final String run = UUID.randomUUID().toString().substring(0, 8);

    @Test
    void addEmailNormalizesAndIsImmediatelyVisibleInProfileAndSearch() throws Exception {
        User user = createUser("ContactEmailAdd" + run);
        String token = tokenFactory.bearerTokenFor(user.getId());
        String email = "contact-" + run + "@example.com";

        mockMvc.perform(post("/api/v1/users/me/emails")
                        .header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"  " + email.toUpperCase(Locale.ROOT) + "  \"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.email").value(email));

        mockMvc.perform(get("/api/v1/users/me")
                        .header("Authorization", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.emails[*].email", hasItem(email)));

        mockMvc.perform(get("/api/v1/users")
                        .header("Authorization", token)
                        .param("email", email.toUpperCase(Locale.ROOT)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].id", hasItem(user.getId().intValue())));

        mockMvc.perform(post("/api/v1/users/me/emails")
                        .header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("EMAIL_ALREADY_IN_USE"));

        mockMvc.perform(post("/api/v1/users/me/emails")
                        .header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"bob@example.com\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("EMAIL_ALREADY_IN_USE"));
    }

    @Test
    void addPhoneStoresNormalizedValueAndRejectsDuplicates() throws Exception {
        User user = createUser("ContactPhoneAdd" + run);
        String token = tokenFactory.bearerTokenFor(user.getId());
        String normalized = dataFactory.uniquePhone();
        String formatted = formatPhone(normalized);

        mockMvc.perform(post("/api/v1/users/me/phones")
                        .header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"phone\":\"" + formatted + "\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.phone").value(normalized));

        mockMvc.perform(get("/api/v1/users")
                        .header("Authorization", token)
                        .param("phone", formatted))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].id", hasItem(user.getId().intValue())));

        mockMvc.perform(post("/api/v1/users/me/phones")
                        .header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"phone\":\"" + normalized + "\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("PHONE_ALREADY_IN_USE"));

        mockMvc.perform(post("/api/v1/users/me/phones")
                        .header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"phone\":\"79002223344\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("PHONE_ALREADY_IN_USE"));
    }

    @Test
    void replaceEmailIsAtomicAndImmediatelyVisible() throws Exception {
        User user = createUser("ContactEmailReplace" + run);
        String token = tokenFactory.bearerTokenFor(user.getId());
        String oldEmail = "old-" + run + "@example.com";
        String newEmail = "new-" + run + "@example.com";
        EmailData old = dataFactory.addEmail(user.getId(), oldEmail);

        mockMvc.perform(put("/api/v1/users/me/emails/" + old.getId())
                        .header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + newEmail.toUpperCase(Locale.ROOT) + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(newEmail));

        assertThat(emailDataRepository.findByEmail(oldEmail)).isEmpty();
        assertThat(emailDataRepository.findByEmail(newEmail)).isPresent();

        mockMvc.perform(get("/api/v1/users")
                        .header("Authorization", token)
                        .param("email", oldEmail))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));
        mockMvc.perform(get("/api/v1/users")
                        .header("Authorization", token)
                        .param("email", newEmail))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].id", hasItem(user.getId().intValue())));

        mockMvc.perform(put("/api/v1/users/me/emails/" + old.getId())
                        .header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"bob@example.com\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("EMAIL_ALREADY_IN_USE"));

        assertThat(emailDataRepository.findById(old.getId()).orElseThrow().getEmail())
                .isEqualTo(newEmail);
    }

    @Test
    void foreignContactIdsAreNotFoundAndUnchanged() throws Exception {
        User attacker = createUser("ContactForeignAttacker" + run);
        User victim = createUser("ContactForeignVictim" + run);
        String attackerToken = tokenFactory.bearerTokenFor(attacker.getId());
        EmailData victimEmail = emailDataRepository.findByUserIdOrderById(victim.getId()).get(0);
        PhoneData victimPhone = phoneDataRepository.findByUserIdOrderById(victim.getId()).get(0);

        mockMvc.perform(put("/api/v1/users/me/emails/" + victimEmail.getId())
                        .header("Authorization", attackerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"hijack-" + run + "@example.com\"}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("CONTACT_NOT_FOUND"));

        mockMvc.perform(delete("/api/v1/users/me/phones/" + victimPhone.getId())
                        .header("Authorization", attackerToken))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("CONTACT_NOT_FOUND"));

        assertThat(emailDataRepository.findById(victimEmail.getId())).isPresent();
        assertThat(phoneDataRepository.findById(victimPhone.getId())).isPresent();
    }

    @Test
    void lastEmailCanBeReplacedButNotDeleted() throws Exception {
        User user = createUser("ContactLastEmail" + run);
        String token = tokenFactory.bearerTokenFor(user.getId());
        List<EmailData> initial = emailDataRepository.findByUserIdOrderById(user.getId());
        assertThat(initial).hasSize(1);
        String replacement = "last-replaced-" + run + "@example.com";

        mockMvc.perform(put("/api/v1/users/me/emails/" + initial.get(0).getId())
                        .header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + replacement + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(replacement));

        assertThat(emailDataRepository.countByUserId(user.getId())).isEqualTo(1);

        mockMvc.perform(delete("/api/v1/users/me/emails/" + initial.get(0).getId())
                        .header("Authorization", token))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("LAST_EMAIL_REQUIRED"));

        mockMvc.perform(get("/api/v1/users/me")
                        .header("Authorization", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.emails", hasSize(1)))
                .andExpect(jsonPath("$.emails[0].email").value(replacement));
    }

    @Test
    void deleteRulesForMultipleAndLastPhones() throws Exception {
        User user = createUser("ContactPhoneDelete" + run);
        String token = tokenFactory.bearerTokenFor(user.getId());
        PhoneData extra = dataFactory.addPhone(user.getId(), dataFactory.uniquePhone());

        mockMvc.perform(delete("/api/v1/users/me/phones/" + extra.getId())
                        .header("Authorization", token))
                .andExpect(status().isNoContent());

        assertThat(phoneDataRepository.countByUserId(user.getId())).isEqualTo(1);

        PhoneData last = phoneDataRepository.findByUserIdOrderById(user.getId()).get(0);
        mockMvc.perform(delete("/api/v1/users/me/phones/" + last.getId())
                        .header("Authorization", token))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("LAST_PHONE_REQUIRED"));

        mockMvc.perform(get("/api/v1/users/me")
                        .header("Authorization", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.phones", hasSize(1)));
    }

    @Test
    void invalidValuesAndMissingAuthenticationAreRejected() throws Exception {
        User user = createUser("ContactValidation" + run);
        String token = tokenFactory.bearerTokenFor(user.getId());

        mockMvc.perform(post("/api/v1/users/me/emails")
                        .header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"not-an-email\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("email"));

        mockMvc.perform(post("/api/v1/users/me/phones")
                        .header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"phone\":\"not-a-phone\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("phone"));

        mockMvc.perform(post("/api/v1/users/me/emails")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"missing-auth-" + run + "@example.com\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));

        mockMvc.perform(put("/api/v1/users/me/emails/0")
                        .header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"zero-" + run + "@example.com\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }

    private User createUser(String name) {
        return dataFactory.createUser(name, LocalDate.of(1990, 1, 1));
    }

    private static String formatPhone(String normalized) {
        return "+7 (" + normalized.substring(1, 4) + ") "
                + normalized.substring(4, 7) + "-"
                + normalized.substring(7, 9) + "-"
                + normalized.substring(9, 11);
    }
}
