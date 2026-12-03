package com.example.banking.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.example.banking.support.AbstractIntegrationTest;
import com.example.banking.support.TestTokenFactory;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.yaml.snakeyaml.Yaml;

import java.io.InputStream;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class OpenApiContractIT extends AbstractIntegrationTest {

    private static final Set<String> HTTP_METHODS =
            Set.of("get", "post", "put", "delete", "patch", "head", "options");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private TestTokenFactory tokenFactory;

    @Test
    void generatedSpecContainsEveryPathAndOperationFromTheContract() throws Exception {
        Map<String, Object> contract = loadContract();
        Map<String, Object> contractPaths = (Map<String, Object>) contract.get("paths");

        MvcResult result = mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode generated = objectMapper.readTree(
                result.getResponse().getContentAsString());
        JsonNode generatedPaths = generated.path("paths");

        assertThat(contractPaths).isNotEmpty();
        for (Map.Entry<String, Object> pathEntry : contractPaths.entrySet()) {
            String path = pathEntry.getKey();
            JsonNode pathNode = generatedPaths.path(path);
            assertThat(pathNode.isMissingNode())
                    .as("path %s is present in /v3/api-docs", path)
                    .isFalse();

            Map<String, Object> operations = (Map<String, Object>) pathEntry.getValue();
            for (String method : operations.keySet()) {
                if (HTTP_METHODS.contains(method)) {
                    assertThat(pathNode.has(method))
                            .as("operation %s %s is present in /v3/api-docs", method, path)
                            .isTrue();
                }
            }
        }

        JsonNode bearer = generated.path("components").path("securitySchemes").path("bearerAuth");
        assertThat(bearer.path("type").asText()).isEqualTo("http");
        assertThat(bearer.path("scheme").asText()).isEqualTo("bearer");
        assertThat(bearer.path("bearerFormat").asText()).isEqualTo("JWT");
    }

    @Test
    void actuatorHealthIsPublicWhileInfoAndMetricsRequireAuthentication() throws Exception {
        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));

        String token = tokenFactory.bearerTokenFor(1L);
        mockMvc.perform(get("/actuator/info"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/actuator/metrics"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/actuator/info")
                        .header("Authorization", token))
                .andExpect(status().isOk());
        mockMvc.perform(get("/actuator/metrics")
                        .header("Authorization", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.names").isArray());
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> loadContract() throws Exception {
        try (InputStream input = OpenApiContractIT.class
                .getResourceAsStream("/contracts/openapi.yaml")) {
            if (input == null) {
                throw new IllegalStateException("Contract resource /contracts/openapi.yaml not found");
            }
            return new Yaml().load(input);
        }
    }
}
