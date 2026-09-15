package com.silva.henrique.core_api.service;

import com.silva.henrique.core_api.domain.company.CompanyRepository;
import com.silva.henrique.core_api.domain.user.User;
import com.silva.henrique.core_api.domain.user.UserRepository;
import com.silva.henrique.core_api.domain.user.UserStatus;
import com.silva.henrique.core_api.email.EmailService;
import com.silva.henrique.core_api.security.JwtService;
import com.silva.henrique.core_api.security.PasswordResetTokenService;
import com.silva.henrique.core_api.security.RefreshTokenService;
import com.silva.henrique.core_api.web.dto.AuthOutput;
import com.silva.henrique.core_api.web.dto.BuyerProfileInput;
import com.silva.henrique.core_api.web.dto.ChangePasswordInput;
import com.silva.henrique.core_api.web.dto.LoginInput;
import com.silva.henrique.core_api.web.dto.RegisterInput;
import com.silva.henrique.core_api.web.dto.ResetPasswordInput;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.UUID;

import static org.springframework.http.HttpStatus.CONFLICT;
import static org.springframework.http.HttpStatus.FORBIDDEN;
import static org.springframework.http.HttpStatus.UNAUTHORIZED;

@Service
public class AuthService {

    private final UserRepository userRepository;
    private final CompanyRepository companyRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final RefreshTokenService refreshTokenService;
    private final CompanyMemberService companyMemberService;
    private final PasswordResetTokenService passwordResetTokenService;
    private final EmailService emailService;

    public AuthService(UserRepository userRepository, CompanyRepository companyRepository, PasswordEncoder passwordEncoder,
                        JwtService jwtService, RefreshTokenService refreshTokenService,
                        CompanyMemberService companyMemberService, PasswordResetTokenService passwordResetTokenService,
                        EmailService emailService) {
        this.userRepository = userRepository;
        this.companyRepository = companyRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.refreshTokenService = refreshTokenService;
        this.companyMemberService = companyMemberService;
        this.passwordResetTokenService = passwordResetTokenService;
        this.emailService = emailService;
    }

    @Transactional
    public AuthSession register(RegisterInput request) {
        if (userRepository.existsByEmail(request.email())) {
            throw new ResponseStatusException(CONFLICT, "E-mail já cadastrado.");
        }
        User user = new User(request.name(), request.email(), passwordEncoder.encode(request.password()));
        userRepository.save(user);
        companyMemberService.activatePendingInvites(request.email(), user.getId());
        return issueTokens(user);
    }

    public AuthSession login(LoginInput request) {
        User user = userRepository.findByEmail(request.email())
                .orElseThrow(() -> new ResponseStatusException(UNAUTHORIZED, "E-mail ou senha inválidos."));

        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw new ResponseStatusException(UNAUTHORIZED, "E-mail ou senha inválidos.");
        }
        requireNotBanned(user);
        return issueTokens(user);
    }

    public AuthSession refresh(String rawRefreshToken) {
        UUID userId = refreshTokenService.validateAndRotate(rawRefreshToken)
                .orElseThrow(() -> new ResponseStatusException(UNAUTHORIZED, "Sessão expirada. Faça login novamente."));

        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResponseStatusException(UNAUTHORIZED, "Usuário não encontrado."));

        requireNotBanned(user);
        return issueTokens(user);
    }

    public void logout(String rawRefreshToken) {
        refreshTokenService.revoke(rawRefreshToken);
    }

    /**
     * Confirma a sessão via access token só — sem tocar no refresh token. Usado no lugar de
     * refresh() pra hidratar/revalidar a sessão no frontend (mount, retomar foco da aba): refresh()
     * ali disparava a cada aba/foco, e como o refresh token é de uso único (rotaciona e invalida o
     * anterior no mesmo instante — RefreshTokenService.validateAndRotate), duas abas revalidando
     * quase ao mesmo tempo com o mesmo token faziam a segunda cair em 401 mesmo com sessão válida.
     */
    public AuthOutput getCurrentUser(UUID userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResponseStatusException(UNAUTHORIZED, "Sessão expirada. Faça login novamente."));
        requireNotBanned(user);
        return toOutput(user);
    }

    @Transactional
    public void changePassword(UUID userId, ChangePasswordInput request) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResponseStatusException(UNAUTHORIZED, "Usuário não encontrado."));

        if (!passwordEncoder.matches(request.currentPassword(), user.getPasswordHash())) {
            throw new ResponseStatusException(UNAUTHORIZED, "Senha atual incorreta.");
        }
        user.setPasswordHash(passwordEncoder.encode(request.newPassword()));
    }

    /**
     * Sempre "sucesso" do ponto de vista do chamador, exista ou não o e-mail — não vazar quais
     * e-mails têm conta cadastrada. Só dispara e-mail se o usuário existir de verdade.
     */
    public void forgotPassword(String email) {
        userRepository.findByEmail(email)
                .ifPresent(user -> emailService.sendPasswordReset(user.getEmail(), passwordResetTokenService.issue(user.getId())));
    }

    @Transactional
    public void resetPassword(ResetPasswordInput input) {
        UUID userId = passwordResetTokenService.validateAndConsume(input.token())
                .orElseThrow(() -> new ResponseStatusException(UNAUTHORIZED, "Link inválido ou expirado."));
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResponseStatusException(UNAUTHORIZED, "Usuário não encontrado."));
        user.setPasswordHash(passwordEncoder.encode(input.newPassword()));
    }

    @Transactional
    public AuthOutput updateBuyerProfile(UUID userId, BuyerProfileInput input) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResponseStatusException(UNAUTHORIZED, "Usuário não encontrado."));
        user.updateBuyerProfile(input.cpfCnpj(), input.phone(), input.address(), input.addressNumber(),
                input.postalCode(), input.province());
        return toOutput(user);
    }

    private void requireNotBanned(User user) {
        if (user.getStatus() == UserStatus.BANNED) {
            throw new ResponseStatusException(FORBIDDEN, "Esta conta foi banida.");
        }
    }

    private AuthSession issueTokens(User user) {
        UUID companyId = companyRepository.findByOwnerUserId(user.getId()).map(c -> c.getId()).orElse(null);
        String accessToken = jwtService.generateAccessToken(user.getId(), user.getEmail(), companyId, user.getRole());
        String refreshToken = refreshTokenService.issue(user.getId());
        return new AuthSession(accessToken, refreshToken, toOutput(user));
    }

    private AuthOutput toOutput(User user) {
        UUID companyId = companyRepository.findByOwnerUserId(user.getId()).map(c -> c.getId()).orElse(null);
        return new AuthOutput(user.getId(), user.getName(), user.getEmail(), companyId, user.getRole(),
                user.getCpfCnpj(), user.getPhone(), user.getAddress(), user.getAddressNumber(),
                user.getPostalCode(), user.getProvince());
    }
}
