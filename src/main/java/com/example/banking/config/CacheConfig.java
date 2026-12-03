package com.example.banking.config;

import com.fasterxml.jackson.annotation.JsonTypeInfo;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.jsontype.BasicPolymorphicTypeValidator;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.cache.Cache;
import org.springframework.cache.annotation.CachingConfigurerSupport;
import org.springframework.cache.interceptor.CacheErrorHandler;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.cache.RedisCacheManager;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.serializer.GenericJackson2JsonRedisSerializer;
import org.springframework.data.redis.serializer.RedisSerializationContext;
import org.springframework.data.redis.serializer.StringRedisSerializer;

import java.time.Duration;
import java.util.Map;

/**
 * Конфигурация кэша Redis.
 *
 * <p>Имена и ключи кэшей:</p>
 * <ul>
 *   <li>{@link #PUBLIC_USER_CACHE} — ключом служит id пользователя;</li>
 *   <li>{@link #USER_SEARCH_CACHE} — ключом служит строка
 *       {@code name|dateOfBirth|phone|email|page|size} с префиксами длины,
 *       которую формирует {@code UserSearchService#searchCacheKey}; она
 *       покрывает все фильтры и поля пагинации.</li>
 * </ul>
 *
 * <p>Статистика включена, поэтому Micrometer публикует метрику
 * {@code cache.gets{cache="userSearch",result="hit"|"miss"}}. Изменения
 * контактов сбрасывают оба кэша после коммита; балансы не кэшируются.</p>
 */
@Configuration
@ConditionalOnProperty(name = "spring.cache.type", havingValue = "redis", matchIfMissing = true)
public class CacheConfig extends CachingConfigurerSupport {

    public static final String PUBLIC_USER_CACHE = "publicUser";
    public static final String USER_SEARCH_CACHE = "userSearch";

    private static final Logger log = LoggerFactory.getLogger(CacheConfig.class);

    @Bean
    public RedisCacheManager cacheManager(RedisConnectionFactory connectionFactory,
                                          AppProperties properties) {
        ObjectMapper objectMapper = new ObjectMapper();
        objectMapper.registerModule(new JavaTimeModule());
        objectMapper.disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
        objectMapper.activateDefaultTyping(
                BasicPolymorphicTypeValidator.builder()
                        .allowIfSubType("com.example.banking.")
                        .allowIfSubType("java.util.")
                        .build(),
                ObjectMapper.DefaultTyping.NON_FINAL,
                JsonTypeInfo.As.PROPERTY);

        GenericJackson2JsonRedisSerializer serializer =
                new GenericJackson2JsonRedisSerializer(objectMapper);

        RedisCacheConfiguration defaults = RedisCacheConfiguration.defaultCacheConfig()
                .disableCachingNullValues()
                .serializeKeysWith(RedisSerializationContext.SerializationPair
                        .fromSerializer(new StringRedisSerializer()))
                .serializeValuesWith(RedisSerializationContext.SerializationPair
                        .fromSerializer(serializer));

        RedisCacheConfiguration publicUser = defaults.entryTtl(
                Duration.ofSeconds(properties.getCache().getPublicUserTtlSeconds()));
        RedisCacheConfiguration userSearch = defaults.entryTtl(
                Duration.ofSeconds(properties.getCache().getUserSearchTtlSeconds()));

        return RedisCacheManager.builder(connectionFactory)
                .cacheDefaults(defaults)
                .withInitialCacheConfigurations(Map.of(
                        PUBLIC_USER_CACHE, publicUser,
                        USER_SEARCH_CACHE, userSearch))
                .transactionAware()
                .enableStatistics()
                .build();
    }

    @Override
    public CacheErrorHandler errorHandler() {
        return new LoggingCacheErrorHandler();
    }

    private static final class LoggingCacheErrorHandler implements CacheErrorHandler {

        @Override
        public void handleCacheGetError(RuntimeException exception, Cache cache, Object key) {
            logFailure(exception, cache.getName(), "get");
        }

        @Override
        public void handleCachePutError(RuntimeException exception, Cache cache, Object key,
                                        Object value) {
            logFailure(exception, cache.getName(), "put");
        }

        @Override
        public void handleCacheEvictError(RuntimeException exception, Cache cache, Object key) {
            logFailure(exception, cache.getName(), "evict");
        }

        @Override
        public void handleCacheClearError(RuntimeException exception, Cache cache) {
            logFailure(exception, cache.getName(), "clear");
        }

        private void logFailure(RuntimeException exception, String cacheName, String operation) {
            log.warn("Сбой операции кэша {} для '{}'; запрос выполняется через базу данных ({})",
                    operation, cacheName, exception.getClass().getSimpleName());
        }
    }
}
