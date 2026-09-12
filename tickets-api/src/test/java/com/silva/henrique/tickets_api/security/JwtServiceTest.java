package com.silva.henrique.tickets_api.security;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import io.jsonwebtoken.security.SignatureException;
import org.junit.jupiter.api.Test;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Date;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtServiceTest {

    private static final String SECRET = "test-secret-com-pelo-menos-32-bytes-de-tamanho!!";

    private final JwtService jwtService = new JwtService(SECRET);

    @Test
    void extractUserId_tokenValidoAssinadoComMesmoSegredo_devolveOSubject() {
        UUID userId = UUID.randomUUID();
        String token = tokenFor(userId, SECRET, Instant.now().plus(15, ChronoUnit.MINUTES));

        assertThat(jwtService.extractUserId(token)).isEqualTo(userId);
    }

    @Test
    void extractUserId_tokenAssinadoComSegredoDiferente_lancaExcecao() {
        String token = tokenFor(UUID.randomUUID(), "outro-segredo-completamente-diferente-32bytes!!",
                Instant.now().plus(15, ChronoUnit.MINUTES));

        assertThatThrownBy(() -> jwtService.extractUserId(token)).isInstanceOf(SignatureException.class);
    }

    @Test
    void extractUserId_tokenExpirado_lancaExcecao() {
        String token = tokenFor(UUID.randomUUID(), SECRET, Instant.now().minus(1, ChronoUnit.MINUTES));

        assertThatThrownBy(() -> jwtService.extractUserId(token)).isInstanceOf(RuntimeException.class);
    }

    @Test
    void construtor_secretNulo_falhaAoSubir() {
        assertThatThrownBy(() -> new JwtService(null)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void construtor_secretEmBranco_falhaAoSubir() {
        assertThatThrownBy(() -> new JwtService("   ")).isInstanceOf(IllegalStateException.class);
    }

    private String tokenFor(UUID userId, String secret, Instant expiration) {
        SecretKey key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        return Jwts.builder()
                .subject(userId.toString())
                .issuedAt(Date.from(Instant.now().minus(1, ChronoUnit.MINUTES)))
                .expiration(Date.from(expiration))
                .signWith(key)
                .compact();
    }
}
