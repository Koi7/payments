package com.example.banking.support;

import com.example.banking.security.JwtService;
import org.springframework.stereotype.Component;

/**
 * Выпускает токены напрямую через {@link JwtService}, чтобы API-тесты US2–US4
 * не зависели от контроллера входа.
 */
@Component
public class TestTokenFactory {

    private final JwtService jwtService;

    public TestTokenFactory(JwtService jwtService) {
        this.jwtService = jwtService;
    }

    public String tokenFor(Long userId) {
        return jwtService.issueToken(userId);
    }

    public String bearerTokenFor(Long userId) {
        return "Bearer " + tokenFor(userId);
    }
}
