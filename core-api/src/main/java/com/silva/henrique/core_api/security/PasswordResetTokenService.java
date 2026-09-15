package com.silva.henrique.core_api.security;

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
 * Token opaco de uso único pra "esqueci minha senha" — mesmo formato do RefreshTokenService (hash
 * SHA-256 -> userId, TTL no Redis, apagado no uso). TTL curto de propósito (diferente do refresh
 * token, de dias): é de uso imediato, então uma janela menor limita a exposição se o e-mail for
 * interceptado depois de já ter sido usado/lido.
 */
@Service
public class PasswordResetTokenService {

    private static final String KEY_PREFIX = "pwreset:";
    private static final Duration TTL = Duration.ofMinutes(45);

    private final StringRedisTemplate redisTemplate;

    public PasswordResetTokenService(StringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    public String issue(UUID userId) {
        String rawToken = generateRawToken();
        redisTemplate.opsForValue().set(KEY_PREFIX + hash(rawToken), userId.toString(), TTL);
        return rawToken;
    }

    public Optional<UUID> validateAndConsume(String rawToken) {
        String key = KEY_PREFIX + hash(rawToken);
        String userId = redisTemplate.opsForValue().get(key);
        if (userId == null) {
            return Optional.empty();
        }
        redisTemplate.delete(key);
        return Optional.of(UUID.fromString(userId));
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
