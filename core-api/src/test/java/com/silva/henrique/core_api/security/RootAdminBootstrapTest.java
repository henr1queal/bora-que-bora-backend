package com.silva.henrique.core_api.security;

import com.silva.henrique.core_api.domain.user.User;
import com.silva.henrique.core_api.domain.user.UserRepository;
import com.silva.henrique.core_api.domain.user.UserRole;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RootAdminBootstrapTest {

    @Mock
    private UserRepository userRepository;

    private User userOf(String email) {
        return new User("Fulano", email, "hash");
    }

    @Test
    void semEmailConfigurado_naoFazNada() {
        new RootAdminBootstrap(userRepository, "").promoteConfiguredRootAdmin();

        verifyNoInteractions(userRepository);
    }

    @Test
    void emailConfiguradoENaoExiste_avisaESeguemSemQuebrar() {
        when(userRepository.findByEmail("root@teste.com")).thenReturn(Optional.empty());

        new RootAdminBootstrap(userRepository, "root@teste.com").promoteConfiguredRootAdmin();

        verify(userRepository, never()).save(any());
    }

    @Test
    void emailConfiguradoEExisteComoUser_promoveARoot() {
        User user = userOf("root@teste.com");
        when(userRepository.findByEmail("root@teste.com")).thenReturn(Optional.of(user));

        new RootAdminBootstrap(userRepository, "root@teste.com").promoteConfiguredRootAdmin();

        assertThat(user.getRole()).isEqualTo(UserRole.ROOT);
        verify(userRepository).save(user);
    }

    @Test
    void emailConfiguradoJaERoot_idempotenteNaoSalvaDeNovo() {
        User user = userOf("root@teste.com");
        user.promoteToRoot();
        when(userRepository.findByEmail("root@teste.com")).thenReturn(Optional.of(user));

        new RootAdminBootstrap(userRepository, "root@teste.com").promoteConfiguredRootAdmin();

        verify(userRepository, never()).save(any());
    }
}
