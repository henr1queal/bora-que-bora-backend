package com.silva.henrique.core_api.service;

import com.silva.henrique.core_api.domain.company.CompanyRepository;
import com.silva.henrique.core_api.domain.user.User;
import com.silva.henrique.core_api.domain.user.UserRepository;
import com.silva.henrique.core_api.email.EmailService;
import com.silva.henrique.core_api.security.JwtService;
import com.silva.henrique.core_api.security.PasswordResetTokenService;
import com.silva.henrique.core_api.security.RefreshTokenService;
import com.silva.henrique.core_api.web.dto.LoginInput;
import com.silva.henrique.core_api.web.dto.ResetPasswordInput;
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
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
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
    @Mock
    private PasswordResetTokenService passwordResetTokenService;
    @Mock
    private EmailService emailService;

    private AuthService authService;

    @BeforeEach
    void setUp() {
        authService = new AuthService(userRepository, companyRepository, passwordEncoder, jwtService,
                refreshTokenService, companyMemberService, passwordResetTokenService, emailService);
    }

    private User activeUser() {
        User user = new User("Fulano", "fulano@teste.com", "hash-real");
        org.springframework.test.util.ReflectionTestUtils.setField(user, "id", UUID.randomUUID());
        return user;
    }

    @Test
    void forgotPassword_emailExistente_emiteTokenEMandaEmail() {
        User user = activeUser();
        when(userRepository.findByEmail("fulano@teste.com")).thenReturn(Optional.of(user));
        when(passwordResetTokenService.issue(user.getId())).thenReturn("token-bruto");

        authService.forgotPassword("fulano@teste.com");

        verify(emailService).sendPasswordReset("fulano@teste.com", "token-bruto");
    }

    @Test
    void forgotPassword_emailInexistente_naoLancaNemMandaEmail() {
        when(userRepository.findByEmail("ninguem@teste.com")).thenReturn(Optional.empty());

        authService.forgotPassword("ninguem@teste.com");

        verify(emailService, never()).sendPasswordReset(any(), any());
        verify(passwordResetTokenService, never()).issue(any());
    }

    @Test
    void resetPassword_tokenValido_trocaSenhaETokenNaoReutilizavel() {
        User user = activeUser();
        when(passwordResetTokenService.validateAndConsume("token-bruto")).thenReturn(Optional.of(user.getId()));
        when(userRepository.findById(user.getId())).thenReturn(Optional.of(user));
        when(passwordEncoder.encode("novaSenha123")).thenReturn("novo-hash");

        authService.resetPassword(new ResetPasswordInput("token-bruto", "novaSenha123"));

        assertThat(user.getPasswordHash()).isEqualTo("novo-hash");
    }

    @Test
    void resetPassword_tokenInvalidoOuExpirado_rejeitaCom401() {
        when(passwordResetTokenService.validateAndConsume("token-invalido")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> authService.resetPassword(new ResetPasswordInput("token-invalido", "novaSenha123")))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("inválido");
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
    void getCurrentUser_usuarioExistenteEAtivo_devolveDadosSemTocarNoRefreshToken() {
        User user = activeUser();
        when(userRepository.findById(user.getId())).thenReturn(Optional.of(user));

        var output = authService.getCurrentUser(user.getId());

        assertThat(output.email()).isEqualTo("fulano@teste.com");
        verify(refreshTokenService, never()).validateAndRotate(any());
        verify(refreshTokenService, never()).issue(any());
    }

    @Test
    void getCurrentUser_usuarioBanido_rejeitaCom403() {
        User user = activeUser();
        user.ban();
        when(userRepository.findById(user.getId())).thenReturn(Optional.of(user));

        assertThatThrownBy(() -> authService.getCurrentUser(user.getId()))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("banida");
    }

    @Test
    void getCurrentUser_usuarioNaoEncontrado_rejeitaCom401() {
        UUID userId = UUID.randomUUID();
        when(userRepository.findById(userId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> authService.getCurrentUser(userId))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("Sessão expirada");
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
