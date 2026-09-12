package com.silva.henrique.core_api.service;

import com.silva.henrique.core_api.domain.user.User;
import com.silva.henrique.core_api.domain.user.UserRepository;
import com.silva.henrique.core_api.domain.user.UserRole;
import com.silva.henrique.core_api.domain.user.UserStatus;
import com.silva.henrique.core_api.security.AuthenticatedPrincipal;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserAdminServiceTest {

    @Mock
    private UserRepository userRepository;

    private UserAdminService userAdminService;

    private User userOf(UserRole role) {
        User user = new User("Fulano", "fulano@teste.com", "hash");
        ReflectionTestUtils.setField(user, "id", UUID.randomUUID());
        ReflectionTestUtils.setField(user, "role", role);
        return user;
    }

    private void loginAs(UserRole role) {
        var principal = new AuthenticatedPrincipal(UUID.randomUUID(), null, role);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, List.of()));
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @org.junit.jupiter.api.BeforeEach
    void setUp() {
        userAdminService = new UserAdminService(userRepository);
    }

    @Test
    void ban_comoRoot_banneUsuarioComum() {
        loginAs(UserRole.ROOT);
        User target = userOf(UserRole.USER);
        when(userRepository.findById(target.getId())).thenReturn(Optional.of(target));

        userAdminService.ban(target.getId());

        assertThat(target.getStatus()).isEqualTo(UserStatus.BANNED);
    }

    @Test
    void ban_semSerRoot_negaAcesso() {
        loginAs(UserRole.USER);
        UUID targetId = UUID.randomUUID();

        assertThatThrownBy(() -> userAdminService.ban(targetId)).isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void ban_outraContaRoot_rejeitaComConflito() {
        loginAs(UserRole.ROOT);
        User target = userOf(UserRole.ROOT);
        when(userRepository.findById(target.getId())).thenReturn(Optional.of(target));

        assertThatThrownBy(() -> userAdminService.ban(target.getId()))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("ROOT");
        assertThat(target.getStatus()).isEqualTo(UserStatus.ACTIVE);
    }

    @Test
    void unban_comoRoot_reativaConta() {
        loginAs(UserRole.ROOT);
        User target = userOf(UserRole.USER);
        target.ban();
        when(userRepository.findById(target.getId())).thenReturn(Optional.of(target));

        userAdminService.unban(target.getId());

        assertThat(target.getStatus()).isEqualTo(UserStatus.ACTIVE);
    }

    @Test
    void unban_semSerRoot_negaAcesso() {
        loginAs(UserRole.USER);
        UUID targetId = UUID.randomUUID();

        assertThatThrownBy(() -> userAdminService.unban(targetId)).isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void list_semSerRoot_negaAcesso() {
        loginAs(UserRole.USER);

        assertThatThrownBy(() -> userAdminService.list("busca", org.springframework.data.domain.Pageable.ofSize(20)))
                .isInstanceOf(AccessDeniedException.class);
    }
}
