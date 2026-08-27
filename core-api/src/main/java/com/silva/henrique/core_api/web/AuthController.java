package com.silva.henrique.core_api.web;

import com.silva.henrique.core_api.security.CurrentUser;
import com.silva.henrique.core_api.service.AuthService;
import com.silva.henrique.core_api.web.dto.AuthOutput;
import com.silva.henrique.core_api.web.dto.ChangePasswordInput;
import com.silva.henrique.core_api.web.dto.LoginInput;
import com.silva.henrique.core_api.web.dto.RefreshInput;
import com.silva.henrique.core_api.web.dto.RegisterInput;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import static org.springframework.http.HttpStatus.CONFLICT;

@RestController
@RequestMapping("/auth")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/register")
    public ResponseEntity<AuthOutput> register(@Valid @RequestBody RegisterInput input) {
        if (CurrentUser.isAuthenticated()) {
            throw new ResponseStatusException(CONFLICT, "Você já está autenticado — faça logout antes de criar outra conta.");
        }
        return ResponseEntity.status(HttpStatus.CREATED).body(authService.register(input));
    }

    @PostMapping("/login")
    public ResponseEntity<AuthOutput> login(@Valid @RequestBody LoginInput input) {
        return ResponseEntity.ok(authService.login(input));
    }

    @PostMapping("/refresh")
    public ResponseEntity<AuthOutput> refresh(@Valid @RequestBody RefreshInput input) {
        return ResponseEntity.ok(authService.refresh(input.refreshToken()));
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(@Valid @RequestBody RefreshInput input) {
        authService.logout(input.refreshToken());
        return ResponseEntity.noContent().build();
    }

    @PutMapping("/change-password")
    public ResponseEntity<Void> changePassword(@Valid @RequestBody ChangePasswordInput input) {
        authService.changePassword(CurrentUser.id(), input);
        return ResponseEntity.noContent().build();
    }
}
