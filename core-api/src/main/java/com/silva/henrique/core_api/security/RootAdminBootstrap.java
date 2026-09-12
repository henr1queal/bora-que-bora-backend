package com.silva.henrique.core_api.security;

import com.silva.henrique.core_api.domain.user.User;
import com.silva.henrique.core_api.domain.user.UserRepository;
import com.silva.henrique.core_api.domain.user.UserRole;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Promove a conta ROOT_ADMIN_EMAIL a ROOT toda vez que a aplicação sobe — idempotente (se já for
 * ROOT, não faz nada). A conta precisa já existir (se cadastrar normalmente primeiro); não cria
 * usuário nem senha do nada. Sem a env var configurada, este componente não faz nada.
 * Sem @Transactional de propósito: findByEmail/save do JpaRepository já são auto-transacionais cada
 * um (SimpleJpaRepository); e mesmo que não fossem, @PostConstruct roda no bean "cru" antes do proxy
 * de AOP existir, então uma @Transactional aqui seria ignorada silenciosamente (mesma pegadinha já
 * encontrada nesta base de código com @PostConstruct + streams).
 */
@Component
public class RootAdminBootstrap {

    private static final Logger log = LoggerFactory.getLogger(RootAdminBootstrap.class);

    private final UserRepository userRepository;
    private final String rootAdminEmail;

    public RootAdminBootstrap(UserRepository userRepository, @Value("${root.admin-email:}") String rootAdminEmail) {
        this.userRepository = userRepository;
        this.rootAdminEmail = rootAdminEmail;
    }

    @PostConstruct
    public void promoteConfiguredRootAdmin() {
        if (rootAdminEmail == null || rootAdminEmail.isBlank()) {
            return;
        }
        User user = userRepository.findByEmail(rootAdminEmail).orElse(null);
        if (user == null) {
            log.warn("ROOT_ADMIN_EMAIL ({}) configurado, mas essa conta ainda não existe — cadastre-se "
                    + "normalmente primeiro, a promoção acontece no próximo restart.", rootAdminEmail);
            return;
        }
        if (user.getRole() != UserRole.ROOT) {
            user.promoteToRoot();
            userRepository.save(user);
            log.info("Conta {} promovida a ROOT.", rootAdminEmail);
        }
    }
}
