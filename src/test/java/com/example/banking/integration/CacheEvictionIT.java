package com.example.banking.integration;

import com.example.banking.api.dto.PageResponse;
import com.example.banking.api.dto.PublicUserResponse;
import com.example.banking.config.CacheConfig;
import com.example.banking.dao.entity.User;
import com.example.banking.service.UserSearchService;
import com.example.banking.support.AbstractIntegrationTest;
import com.example.banking.support.TestDataFactory;
import com.example.banking.support.TestTokenFactory;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.http.MediaType;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.utility.DockerImageName;

import java.time.LocalDate;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Проверяет кэш модели чтения в Redis и сброс после коммита.
 */
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class CacheEvictionIT extends AbstractIntegrationTest {

    private static final GenericContainer<?> REDIS =
            new GenericContainer<>(DockerImageName.parse("redis:7-alpine"))
                    .withExposedPorts(6379);

    static {
        REDIS.start();
    }

    @DynamicPropertySource
    static void redisProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.cache.type", () -> "redis");
        registry.add("spring.redis.host", REDIS::getHost);
        registry.add("spring.redis.port", () -> REDIS.getMappedPort(6379));
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private CacheManager cacheManager;

    @Autowired
    private TestDataFactory dataFactory;

    @Autowired
    private TestTokenFactory tokenFactory;

    private final String run = UUID.randomUUID().toString().substring(0, 8);

    @Test
    void contactChangeEvictsProfileAndSearchCacheWithoutCachingBalance() throws Exception {
        User user = dataFactory.createUser(
                "CacheUser" + run, LocalDate.of(1990, 1, 1));
        String token = tokenFactory.bearerTokenFor(user.getId());
        String name = user.getName();

        Cache publicUserCache = cacheManager.getCache(CacheConfig.PUBLIC_USER_CACHE);
        Cache userSearchCache = cacheManager.getCache(CacheConfig.USER_SEARCH_CACHE);
        assertThat(publicUserCache).isNotNull();
        assertThat(userSearchCache).isNotNull();
        publicUserCache.clear();
        userSearchCache.clear();

        mockMvc.perform(get("/api/v1/users/" + user.getId())
                        .header("Authorization", token))
                .andExpect(status().isOk());

        Cache.ValueWrapper cachedProfile = publicUserCache.get(user.getId());
        assertThat(cachedProfile).isNotNull();
        assertThat(cachedProfile.get()).isInstanceOf(PublicUserResponse.class);
        assertThat(objectMapper.writeValueAsString(cachedProfile.get()))
                .doesNotContain("balance");

        mockMvc.perform(get("/api/v1/users")
                        .header("Authorization", token)
                        .param("name", name))
                .andExpect(status().isOk());

        String searchKey = UserSearchService.searchCacheKey(
                name, null, null, null, 0, 20);
        Cache.ValueWrapper cachedSearch = userSearchCache.get(searchKey);
        assertThat(cachedSearch).isNotNull();
        assertThat(cachedSearch.get()).isInstanceOf(PageResponse.class);
        assertThat(objectMapper.writeValueAsString(cachedSearch.get()))
                .doesNotContain("balance");

        String newPhone = dataFactory.uniquePhone();
        mockMvc.perform(post("/api/v1/users/me/phones")
                        .header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"phone\":\"" + newPhone + "\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.phone").value(newPhone));

        assertThat(publicUserCache.get(user.getId())).isNull();
        assertThat(userSearchCache.get(searchKey)).isNull();

        mockMvc.perform(get("/api/v1/users/" + user.getId())
                        .header("Authorization", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.phones[*].phone")
                        .value(org.hamcrest.Matchers.hasItem(newPhone)));

        mockMvc.perform(get("/api/v1/users")
                        .header("Authorization", token)
                        .param("name", name))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].phones[*].phone")
                        .value(org.hamcrest.Matchers.hasItem(newPhone)));
    }
}
