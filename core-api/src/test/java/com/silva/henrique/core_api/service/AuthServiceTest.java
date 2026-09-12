package com.silva.henrique.core_api.service;

import com.silva.henrique.core_api.domain.company.CompanyRepository;
import com.silva.henrique.core_api.domain.user.User;
import com.silva.henrique.core_api.domain.user.UserRepository;
import com.silva.henrique.core_api.security.JwtService;
import com.silva.henrique.core_api.security.RefreshTokenService;
import com.silva.henrique.core_api.web.dto.LoginInput;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.server.ResponseStatusException;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock
    private UserRepository userRepository;
    @Mock
    private CompanyRepository companyRepository;
    @Mock
    private PasswordEncoder passwordEncoder;
    @Mock
    private JwtService jwtService;
    @Mock
    private RefreshTokenService refreshTokenService;
    @Mock
    private CompanyMemberService companyMemberService;

    private AuthService authService;

    @BeforeEach
    void setUp() {
        authService = new AuthService(userRepository, companyRepository, passwordEncoder, jwtService,
                refreshTokenService, companyMemberService);
    }

    private User activeUser() {
        User user = new User("Fulano", "fulano@teste.com", "hash-real");
        org.springframework.test.util.ReflectionTestUtils.setField(user, "id", UUID.randomUUID());
        return user;
    }

    @Test
    void login_senhaCorretaEContaAtiva_emiteTokens() {
        User user = activeUser();
        when(userRepository.findByEmail("fulano@teste.com")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("senha123", "hash-real")).thenReturn(true);
        when(jwtService.generateAccessToken(any(), any(), any(), any())).thenReturn("access-token");
        when(refreshTokenService.issue(user.getId())).thenReturn("refresh-token");

        AuthSession session = authService.login(new LoginInput("fulano@teste.com", "senha123"));

        assertThat(session.accessToken()).isEqualTo("access-token");
    }

    @Test
    void login_contaBanida_rejeitaMesmoComSenhaCorreta() {
        User user = activeUser();
        user.ban();
        when(userRepository.findByEmail("fulano@teste.com")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("senha123", "hash-real")).thenReturn(true);

        assertThatThrownBy(() -> authService.login(new LoginInput("fulano@teste.com", "senha123")))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("banida");
    }

    @Test
    void login_senhaErrada_rejeitaAntesDeChecarBanimento() {
        User user = activeUser();
        user.ban();
        when(userRepository.findByEmail("fulano@teste.com")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("senhaErrada", "hash-real")).thenReturn(false);

        assertThatThrownBy(() -> authService.login(new LoginInput("fulano@teste.com", "senhaErrada")))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("inválidos");
    }
}
