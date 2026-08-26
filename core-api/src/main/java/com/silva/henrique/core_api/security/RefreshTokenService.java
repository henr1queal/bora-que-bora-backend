package com.silva.henrique.core_api.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.Base64;
import java.util.Optional;
import java.util.UUID;

/**
 * Refresh token opaco (não é JWT): guardado no Redis como hash -> userId, com TTL.
 * Opaco + revogável server-side é mais simples de invalidar do que um segundo JWT com blocklist.
 */
@Service
public class RefreshTokenService {

    private static final String KEY_PREFIX = "refresh:";

    private final StringRedisTemplate redisTemplate;
    private final Duration ttl;

    public RefreshTokenService(StringRedisTemplate redisTemplate,
                                @Value("${security.jwt.refresh-expiration-days}") long refreshExpirationDays) {
        this.redisTemplate = redisTemplate;
        this.ttl = Duration.ofDays(refreshExpirationDays);
    }

    public String issue(UUID userId) {
        String rawToken = generateRawToken();
        redisTemplate.opsForValue().set(KEY_PREFIX + hash(rawToken), userId.toString(), ttl);
        return rawToken;
    }

    /** Valida o token e o rotaciona (uso único) — se reaparecer depois de rotacionado, é sinal de token roubado. */
    public Optional<UUID> validateAndRotate(String rawToken) {
        String key = KEY_PREFIX + hash(rawToken);
        String userId = redisTemplate.opsForValue().get(key);
        if (userId == null) {
            return Optional.empty();
        }
        redisTemplate.delete(key);
        return Optional.of(UUID.fromString(userId));
    }

    public void revoke(String rawToken) {
        redisTemplate.delete(KEY_PREFIX + hash(rawToken));
    }

    private String generateRawToken() {
        return UUID.randomUUID().toString() + UUID.randomUUID();
    }

    private String hash(String rawToken) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hashed = digest.digest(rawToken.getBytes(StandardCharsets.UTF_8));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(hashed);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 não disponível na JVM", e);
        }
    }
}
