package com.example.banking.unit.security;

import com.example.banking.config.AppProperties;
import com.example.banking.security.AuthUser;
import com.example.banking.security.JwtService;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtServiceTest {

    private static final String SECRET = "unit-test-secret-with-at-least-32-bytes!!";
    private static final Instant NOW = Instant.parse("2026-01-15T10:00:00Z");

    private AppProperties properties;

    @BeforeEach
    void setUp() {
        properties = new AppProperties();
        properties.getJwt().setSecret(SECRET);
        properties.getJwt().setExpirationSeconds(86_400);
    }

    @Test
    void issuesTokenWithOnlyUserIdAsCustomClaim() {
        JwtService jwtService = serviceAt(NOW);
        String token = jwtService.issueToken(42L);

        Claims claims = parse(token);

        assertThat(((Number) claims.get("userId")).longValue()).isEqualTo(42L);
        assertThat(claims.keySet()).containsExactlyInAnyOrder("userId", "iat", "exp");
        assertThat(claims.getIssuedAt().toInstant()).isEqualTo(NOW);
        assertThat(claims.getExpiration().toInstant()).isEqualTo(NOW.plusSeconds(86_400));
    }

    @Test
    void parsesValidTokenIntoPrincipal() {
        JwtService jwtService = serviceAt(NOW);

        AuthUser user = jwtService.parseToken(jwtService.issueToken(7L));

        assertThat(user.getId()).isEqualTo(7L);
        assertThat(user.getName()).isEqualTo("7");
    }

    @Test
    void rejectsExpiredTokenAfterClockSkew() {
        String token = serviceAt(NOW).issueToken(1L);
        JwtService afterExpiry = serviceAt(NOW.plusSeconds(86_400 + 61));

        assertThatThrownBy(() -> afterExpiry.parseToken(token))
                .isInstanceOf(ExpiredJwtException.class);
    }

    @Test
    void rejectsTamperedToken() {
        JwtService jwtService = serviceAt(NOW);
        String token = jwtService.issueToken(1L);
        String[] parts = token.split("\\.");
        char replacement = parts[2].charAt(0) == 'A' ? 'B' : 'A';
        parts[2] = replacement + parts[2].substring(1);
        String tampered = String.join(".", parts);

        assertThatThrownBy(() -> jwtService.parseToken(tampered))
                .isInstanceOf(JwtException.class);
    }

    @Test
    void rejectsMalformedEmptyAndMissingTokens() {
        JwtService jwtService = serviceAt(NOW);

        assertThatThrownBy(() -> jwtService.parseToken("not-a-token"))
                .isInstanceOfAny(JwtException.class, IllegalArgumentException.class);
        assertThatThrownBy(() -> jwtService.parseToken(""))
                .isInstanceOfAny(JwtException.class, IllegalArgumentException.class);
        assertThatThrownBy(() -> jwtService.parseToken(null))
                .isInstanceOfAny(JwtException.class, IllegalArgumentException.class);
    }

    @Test
    void rejectsSecretShorterThan32BytesAtStartup() {
        AppProperties shortSecret = new AppProperties();
        shortSecret.getJwt().setSecret("short");

        assertThatThrownBy(() -> new JwtService(shortSecret, Clock.fixed(NOW, ZoneOffset.UTC)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("at least 32 bytes");
    }

    private JwtService serviceAt(Instant instant) {
        return new JwtService(properties, Clock.fixed(instant, ZoneOffset.UTC));
    }

    private Claims parse(String token) {
        return Jwts.parserBuilder()
                .setSigningKey(Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8)))
                .setClock(() -> java.util.Date.from(NOW))
                .build()
                .parseClaimsJws(token)
                .getBody();
    }
}
