package com.silva.henrique.core_api.security;

import com.silva.henrique.core_api.domain.user.UserRole;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtServiceTest {

    private static final String SECRET = "test-secret-com-pelo-menos-32-bytes-de-tamanho!!";

    @Test
    void geraETornaAParsearOMesmoUserIdECompanyIdERole() {
        JwtService jwtService = new JwtService(SECRET, 15);
        UUID userId = UUID.randomUUID();
        UUID companyId = UUID.randomUUID();

        String token = jwtService.generateAccessToken(userId, "user@teste.com", companyId, UserRole.ROOT);
        AuthenticatedPrincipal principal = jwtService.parsePrincipal(token);

        assertThat(principal.userId()).isEqualTo(userId);
        assertThat(principal.companyId()).isEqualTo(companyId);
        assertThat(principal.role()).isEqualTo(UserRole.ROOT);
    }

    @Test
    void construtor_secretNulo_falhaAoSubir() {
        assertThatThrownBy(() -> new JwtService(null, 15)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void construtor_secretEmBranco_falhaAoSubir() {
        assertThatThrownBy(() -> new JwtService("   ", 15)).isInstanceOf(IllegalStateException.class);
    }
}
