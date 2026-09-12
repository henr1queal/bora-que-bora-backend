package com.silva.henrique.core_api.security;

import com.silva.henrique.core_api.domain.user.UserRole;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Date;
import java.util.UUID;

@Service
public class JwtService {

    private static final String CLAIM_COMPANY_ID = "companyId";
    private static final String CLAIM_ROLE = "role";

    private final SecretKey key;
    private final long accessExpirationMinutes;

    public JwtService(@Value("${security.jwt.secret}") String secret,
                       @Value("${security.jwt.access-expiration-minutes}") long accessExpirationMinutes) {
        if (secret == null || secret.isBlank()) {
            throw new IllegalStateException(
                    "JWT_SECRET não configurado — defina a variável de ambiente (mínimo 32 bytes) antes de subir a aplicação.");
        }
        this.key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        this.accessExpirationMinutes = accessExpirationMinutes;
    }

    /** companyId é opcional — nem todo usuário tem empresa. Fica na claim pro client não precisar consultar. */
    public String generateAccessToken(UUID userId, String email, UUID companyId, UserRole role) {
        Instant now = Instant.now();
        var builder = Jwts.builder()
                .subject(userId.toString())
                .claim("email", email)
                .claim(CLAIM_ROLE, role.name())
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plus(accessExpirationMinutes, ChronoUnit.MINUTES)));

        if (companyId != null) {
            builder.claim(CLAIM_COMPANY_ID, companyId.toString());
        }

        return builder.signWith(key).compact();
    }

    public AuthenticatedPrincipal parsePrincipal(String token) {
        Claims claims = Jwts.parser().verifyWith(key).build().parseSignedClaims(token).getPayload();
        UUID userId = UUID.fromString(claims.getSubject());
        Object companyIdClaim = claims.get(CLAIM_COMPANY_ID);
        UUID companyId = companyIdClaim == null ? null : UUID.fromString((String) companyIdClaim);
        Object roleClaim = claims.get(CLAIM_ROLE);
        // tokens emitidos antes desta feature não têm a claim — trata como USER (nunca ROOT por omissão).
        UserRole role = roleClaim == null ? UserRole.USER : UserRole.valueOf((String) roleClaim);
        return new AuthenticatedPrincipal(userId, companyId, role);
    }
}
