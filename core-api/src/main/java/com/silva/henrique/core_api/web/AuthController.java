package com.silva.henrique.core_api.web;

import com.silva.henrique.core_api.security.CurrentUser;
import com.silva.henrique.core_api.service.AuthService;
import com.silva.henrique.core_api.service.AuthSession;
import com.silva.henrique.core_api.web.dto.AuthOutput;
import com.silva.henrique.core_api.web.dto.BuyerProfileInput;
import com.silva.henrique.core_api.web.dto.ChangePasswordInput;
import com.silva.henrique.core_api.web.dto.ForgotPasswordInput;
import com.silva.henrique.core_api.web.dto.LoginInput;
import com.silva.henrique.core_api.web.dto.RegisterInput;
import com.silva.henrique.core_api.web.dto.ResetPasswordInput;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;

import static org.springframework.http.HttpStatus.CONFLICT;
import static org.springframework.http.HttpStatus.UNAUTHORIZED;

@RestController
@RequestMapping("/auth")
public class AuthController {

    private static final String ACCESS_COOKIE = "accessToken";
    private static final String REFRESH_COOKIE = "refreshToken";

    private final AuthService authService;
    private final boolean cookieSecure;
    private final String cookieDomain;
    private final long accessExpirationMinutes;
    private final long refreshExpirationDays;

    public AuthController(AuthService authService,
                           @Value("${security.cookie.secure}") boolean cookieSecure,
                           @Value("${security.cookie.domain}") String cookieDomain,
                           @Value("${security.jwt.access-expiration-minutes}") long accessExpirationMinutes,
                           @Value("${security.jwt.refresh-expiration-days}") long refreshExpirationDays) {
        this.authService = authService;
        this.cookieSecure = cookieSecure;
        this.cookieDomain = cookieDomain;
        this.accessExpirationMinutes = accessExpirationMinutes;
        this.refreshExpirationDays = refreshExpirationDays;
    }

    @PostMapping("/register")
    public ResponseEntity<AuthOutput> register(@Valid @RequestBody RegisterInput input, HttpServletResponse response) {
        if (CurrentUser.isAuthenticated()) {
            throw new ResponseStatusException(CONFLICT, "Você já está autenticado — faça logout antes de criar outra conta.");
        }
        AuthSession session = authService.register(input);
        setSessionCookies(response, session);
        return ResponseEntity.status(HttpStatus.CREATED).body(session.user());
    }

    @PostMapping("/login")
    public ResponseEntity<AuthOutput> login(@Valid @RequestBody LoginInput input, HttpServletResponse response) {
        AuthSession session = authService.login(input);
        setSessionCookies(response, session);
        return ResponseEntity.ok(session.user());
    }

    @PostMapping("/refresh")
    public ResponseEntity<AuthOutput> refresh(@CookieValue(name = REFRESH_COOKIE, required = false) String refreshToken,
                                               HttpServletResponse response) {
        if (refreshToken == null) {
            throw new ResponseStatusException(UNAUTHORIZED, "Sessão expirada. Faça login novamente.");
        }
        AuthSession session = authService.refresh(refreshToken);
        setSessionCookies(response, session);
        return ResponseEntity.ok(session.user());
    }

    /**
     * Revalida a sessão via access token só (nunca rotaciona o refresh token) — usado pelo frontend
     * pra hidratar/revalidar no lugar de bater direto em /auth/refresh (ver AuthService.getCurrentUser).
     */
    @GetMapping("/me")
    public ResponseEntity<AuthOutput> me() {
        return ResponseEntity.ok(authService.getCurrentUser(CurrentUser.id()));
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(@CookieValue(name = REFRESH_COOKIE, required = false) String refreshToken,
                                        HttpServletResponse response) {
        if (refreshToken != null) {
            authService.logout(refreshToken);
        }
        clearSessionCookies(response);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/forgot-password")
    public ResponseEntity<Void> forgotPassword(@Valid @RequestBody ForgotPasswordInput input) {
        authService.forgotPassword(input.email());
        return ResponseEntity.accepted().build();
    }

    @PostMapping("/reset-password")
    public ResponseEntity<Void> resetPassword(@Valid @RequestBody ResetPasswordInput input) {
        authService.resetPassword(input);
        return ResponseEntity.noContent().build();
    }

    @PutMapping("/change-password")
    public ResponseEntity<Void> changePassword(@Valid @RequestBody ChangePasswordInput input) {
        authService.changePassword(CurrentUser.id(), input);
        return ResponseEntity.noContent().build();
    }

    /** Salva os dados de comprador (CPF, telefone, endereço) pra pré-preencher o checkout da próxima vez. */
    @PutMapping("/buyer-profile")
    public ResponseEntity<AuthOutput> updateBuyerProfile(@RequestBody BuyerProfileInput input) {
        return ResponseEntity.ok(authService.updateBuyerProfile(CurrentUser.id(), input));
    }

    private void setSessionCookies(HttpServletResponse response, AuthSession session) {
        addCookie(response, ACCESS_COOKIE, session.accessToken(), Duration.ofMinutes(accessExpirationMinutes));
        addCookie(response, REFRESH_COOKIE, session.refreshToken(), Duration.ofDays(refreshExpirationDays));
    }

    private void clearSessionCookies(HttpServletResponse response) {
        addCookie(response, ACCESS_COOKIE, "", Duration.ZERO);
        addCookie(response, REFRESH_COOKIE, "", Duration.ZERO);
    }

    private void addCookie(HttpServletResponse response, String name, String value, Duration maxAge) {
        ResponseCookie.ResponseCookieBuilder builder = ResponseCookie.from(name, value)
                .httpOnly(true)
                .secure(cookieSecure)
                .sameSite("Lax")
                .path("/")
                .maxAge(maxAge);
        if (cookieDomain != null && !cookieDomain.isBlank()) {
            builder.domain(cookieDomain);
        }
        response.addHeader(HttpHeaders.SET_COOKIE, builder.build().toString());
    }
}
