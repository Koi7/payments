package com.example.banking.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Getter
@Setter
@ConfigurationProperties(prefix = "app")
public class AppProperties {

    private final Jwt jwt = new Jwt();
    private final Accrual accrual = new Accrual();
    private final CacheSettings cache = new CacheSettings();
    private final Openapi openapi = new Openapi();

    @Getter
    @Setter
    public static class Jwt {
        private String secret;
        private long expirationSeconds = 86_400;
    }

    @Getter
    @Setter
    public static class Accrual {
        private boolean enabled = true;
        private long intervalMs = 30_000;
    }

    @Getter
    @Setter
    public static class CacheSettings {
        private long publicUserTtlSeconds = 60;
        private long userSearchTtlSeconds = 60;
    }

    @Getter
    @Setter
    public static class Openapi {
        private String serverUrl = "http://localhost:8080";
    }
}
