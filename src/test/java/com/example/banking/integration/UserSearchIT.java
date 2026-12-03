package com.example.banking.integration;

import com.example.banking.dao.entity.User;
import com.example.banking.support.AbstractIntegrationTest;
import com.example.banking.support.TestDataFactory;
import com.example.banking.support.TestTokenFactory;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class UserSearchIT extends AbstractIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private TestDataFactory dataFactory;

    @Autowired
    private TestTokenFactory tokenFactory;

    private final String run = UUID.randomUUID().toString().substring(0, 8);

    @Test
    void nameFilterIsCaseSensitivePrefixWithTrimmedInputAndNoBalance() throws Exception {
        String marker = "Us3Name" + run;
        User upper = dataFactory.createUser(marker + "CaseUpper", LocalDate.of(1990, 1, 1));
        User lower = dataFactory.createUser(
                marker.toLowerCase(Locale.ROOT) + "caseLower", LocalDate.of(1991, 1, 1));
        dataFactory.createUser("X" + marker + "CaseOther", LocalDate.of(1992, 1, 1));

        mockMvc.perform(get("/api/v1/users")
                        .header("Authorization", tokenFactory.bearerTokenFor(1L))
                        .param("name", "  " + marker + "Case  "))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].id").value(upper.getId()))
                .andExpect(jsonPath("$.content[0].name").value(marker + "CaseUpper"))
                .andExpect(jsonPath("$.content[0].balance").doesNotExist())
                .andExpect(jsonPath("$.content[0].passwordHash").doesNotExist())
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(20))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.totalPages").value(1))
                .andExpect(jsonPath("$.first").value(true))
                .andExpect(jsonPath("$.last").value(true));

        mockMvc.perform(get("/api/v1/users")
                        .header("Authorization", tokenFactory.bearerTokenFor(1L))
                        .param("name", marker.toLowerCase(Locale.ROOT) + "case"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].id").value(lower.getId()));
    }

    @Test
    void dateOfBirthFilterIsStrictAndAcceptsBothWireFormats() throws Exception {
        String marker = "Us3Date" + run;
        User bornOnBoundary = dataFactory.createUser(marker + "On", LocalDate.of(1990, 5, 1));
        User bornAfter = dataFactory.createUser(marker + "After", LocalDate.of(1990, 5, 2));

        mockMvc.perform(get("/api/v1/users")
                        .header("Authorization", tokenFactory.bearerTokenFor(1L))
                        .param("name", marker)
                        .param("dateOfBirth", "1990-05-01"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].id").value(bornAfter.getId()))
                .andExpect(jsonPath("$.content[0].dateOfBirth").value("02.05.1990"));

        mockMvc.perform(get("/api/v1/users")
                        .header("Authorization", tokenFactory.bearerTokenFor(1L))
                        .param("name", marker)
                        .param("dateOfBirth", "01.05.1990"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].id").value(bornAfter.getId()));

        mockMvc.perform(get("/api/v1/users")
                        .header("Authorization", tokenFactory.bearerTokenFor(1L))
                        .param("name", marker)
                        .param("dateOfBirth", "1990-05-02"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(0))
                .andExpect(jsonPath("$.totalElements").value(0));

        org.assertj.core.api.Assertions.assertThat(bornOnBoundary.getId())
                .isNotEqualTo(bornAfter.getId());
    }

    @Test
    void phoneFilterMatchesExactNormalizedValue() throws Exception {
        String marker = "Us3Phone" + run;
        User user = dataFactory.createUser(marker, LocalDate.of(1990, 1, 1));
        dataFactory.addPhone(user.getId(), "79123456789");

        mockMvc.perform(get("/api/v1/users")
                        .header("Authorization", tokenFactory.bearerTokenFor(1L))
                        .param("name", marker)
                        .param("phone", "+7 (912) 345-67-89"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].id").value(user.getId()))
                .andExpect(jsonPath("$.content[0].phones[*].phone")
                        .value(org.hamcrest.Matchers.hasItem("79123456789")));

        mockMvc.perform(get("/api/v1/users")
                        .header("Authorization", tokenFactory.bearerTokenFor(1L))
                        .param("name", marker)
                        .param("phone", "89123456789"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1));

        mockMvc.perform(get("/api/v1/users")
                        .header("Authorization", tokenFactory.bearerTokenFor(1L))
                        .param("name", marker)
                        .param("phone", "79123456780"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(0));

        mockMvc.perform(get("/api/v1/users")
                        .header("Authorization", tokenFactory.bearerTokenFor(1L))
                        .param("name", marker)
                        .param("phone", "not-a-phone"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("phone"));
    }

    @Test
    void emailFilterMatchesExactValueCaseInsensitively() throws Exception {
        String marker = "Us3Email" + run;
        String email = "search-" + run + "@example.com";
        User user = dataFactory.createUser(marker, LocalDate.of(1990, 1, 1));
        dataFactory.addEmail(user.getId(), email);

        mockMvc.perform(get("/api/v1/users")
                        .header("Authorization", tokenFactory.bearerTokenFor(1L))
                        .param("name", marker)
                        .param("email", email.toUpperCase(Locale.ROOT)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].id").value(user.getId()));

        mockMvc.perform(get("/api/v1/users")
                        .header("Authorization", tokenFactory.bearerTokenFor(1L))
                        .param("name", marker)
                        .param("email", "other-" + run + "@example.com"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(0));

        mockMvc.perform(get("/api/v1/users")
                        .header("Authorization", tokenFactory.bearerTokenFor(1L))
                        .param("name", marker)
                        .param("email", "not-an-email"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("email"));
    }

    @Test
    void percentAndUnderscoreInNameAreLiteralCharacters() throws Exception {
        String marker = "Us3Wild" + run;
        User literalPercent = dataFactory.createUser(marker + "Percent%One", LocalDate.of(1990, 1, 1));
        dataFactory.createUser(marker + "PercentXOne", LocalDate.of(1990, 1, 1));
        User literalUnderscore = dataFactory.createUser(marker + "Under_Score", LocalDate.of(1990, 1, 1));
        dataFactory.createUser(marker + "UnderXScore", LocalDate.of(1990, 1, 1));

        mockMvc.perform(get("/api/v1/users")
                        .header("Authorization", tokenFactory.bearerTokenFor(1L))
                        .param("name", marker + "Percent%"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].id").value(literalPercent.getId()))
                .andExpect(jsonPath("$.content[0].name").value(marker + "Percent%One"));

        mockMvc.perform(get("/api/v1/users")
                        .header("Authorization", tokenFactory.bearerTokenFor(1L))
                        .param("name", marker + "Under_"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].id").value(literalUnderscore.getId()))
                .andExpect(jsonPath("$.content[0].name").value(marker + "Under_Score"));
    }

    @Test
    void allFiltersCombineWithAndSemantics() throws Exception {
        String marker = "Us3Combo" + run;
        String email = "combo-" + run + "@example.com";
        User combo = dataFactory.createUser(marker, LocalDate.of(1988, 8, 8));
        dataFactory.addEmail(combo.getId(), email);
        dataFactory.addPhone(combo.getId(), "79123456701");

        mockMvc.perform(get("/api/v1/users")
                        .header("Authorization", tokenFactory.bearerTokenFor(1L))
                        .param("name", marker)
                        .param("dateOfBirth", "1988-08-07")
                        .param("phone", "79123456701")
                        .param("email", email))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].id").value(combo.getId()));

        mockMvc.perform(get("/api/v1/users")
                        .header("Authorization", tokenFactory.bearerTokenFor(1L))
                        .param("name", marker)
                        .param("dateOfBirth", "1988-08-08")
                        .param("phone", "79123456701")
                        .param("email", email))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(0));

        mockMvc.perform(get("/api/v1/users")
                        .header("Authorization", tokenFactory.bearerTokenFor(1L))
                        .param("name", marker)
                        .param("dateOfBirth", "1988-08-07")
                        .param("phone", "79123456701")
                        .param("email", "other-" + run + "@example.com"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(0));
    }

    @Test
    void paginationIsStableAndBoundsAreEnforced() throws Exception {
        String marker = "Us3Page" + run;
        List<Long> expectedIds = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            expectedIds.add(dataFactory.createUser(
                    marker + i, LocalDate.of(1990, 1, 1).plusDays(i)).getId());
        }

        mockMvc.perform(get("/api/v1/users")
                        .header("Authorization", tokenFactory.bearerTokenFor(1L))
                        .param("name", marker)
                        .param("page", "0")
                        .param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(2))
                .andExpect(jsonPath("$.content[0].id").value(expectedIds.get(0)))
                .andExpect(jsonPath("$.content[1].id").value(expectedIds.get(1)))
                .andExpect(jsonPath("$.totalElements").value(5))
                .andExpect(jsonPath("$.totalPages").value(3))
                .andExpect(jsonPath("$.first").value(true))
                .andExpect(jsonPath("$.last").value(false));

        mockMvc.perform(get("/api/v1/users")
                        .header("Authorization", tokenFactory.bearerTokenFor(1L))
                        .param("name", marker)
                        .param("page", "2")
                        .param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].id").value(expectedIds.get(4)))
                .andExpect(jsonPath("$.first").value(false))
                .andExpect(jsonPath("$.last").value(true));

        mockMvc.perform(get("/api/v1/users")
                        .header("Authorization", tokenFactory.bearerTokenFor(1L))
                        .param("name", marker)
                        .param("page", "5")
                        .param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(0))
                .andExpect(jsonPath("$.totalElements").value(5))
                .andExpect(jsonPath("$.totalPages").value(3));

        mockMvc.perform(get("/api/v1/users")
                        .header("Authorization", tokenFactory.bearerTokenFor(1L))
                        .param("name", marker)
                        .param("size", "101"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.fieldErrors[0].field",
                        containsString("size")));

        mockMvc.perform(get("/api/v1/users")
                        .header("Authorization", tokenFactory.bearerTokenFor(1L))
                        .param("name", marker)
                        .param("size", "0"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

        mockMvc.perform(get("/api/v1/users")
                        .header("Authorization", tokenFactory.bearerTokenFor(1L))
                        .param("name", marker)
                        .param("page", "-1"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }

    @Test
    void searchRequiresAuthenticationAndRejectsInvalidDate() throws Exception {
        mockMvc.perform(get("/api/v1/users"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));

        mockMvc.perform(get("/api/v1/users")
                        .header("Authorization", tokenFactory.bearerTokenFor(1L)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isArray())
                .andExpect(jsonPath("$.content[0].id").isNumber())
                .andExpect(jsonPath("$.content[0].balance").doesNotExist())
                .andExpect(jsonPath("$.size").value(20));

        mockMvc.perform(get("/api/v1/users")
                        .header("Authorization", tokenFactory.bearerTokenFor(1L))
                        .param("name", "Us3Date" + run)
                        .param("dateOfBirth", "not-a-date"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("dateOfBirth"));

        mockMvc.perform(get("/api/v1/users")
                        .header("Authorization", tokenFactory.bearerTokenFor(1L))
                        .param("name", "   "))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("name"));
    }
}
