package com.silva.henrique.core_api.security;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import java.util.Arrays;

/**
 * Aviso de startup (não bloqueia a subida) quando configuração claramente de dev sobrevive fora do
 * profile "dev" — COOKIE_SECURE=false deixaria o cookie de sessão sem a flag Secure, e FRONTEND_ORIGIN
 * apontando pra localhost faria o CORS rejeitar o frontend real em produção.
 */
@Component
public class ProductionConfigValidator {

    private static final Logger log = LoggerFactory.getLogger(ProductionConfigValidator.class);

    public ProductionConfigValidator(Environment environment,
                                      @Value("${security.cookie.secure}") boolean cookieSecure,
                                      @Value("${app.frontend-origin}") String frontendOrigin) {
        boolean devProfile = Arrays.asList(environment.getActiveProfiles()).contains("dev");
        checkAndWarn(devProfile, cookieSecure, frontendOrigin);
    }

    static void checkAndWarn(boolean devProfile, boolean cookieSecure, String frontendOrigin) {
        if (devProfile) {
            return;
        }
        if (!cookieSecure) {
            log.warn("COOKIE_SECURE=false fora do profile 'dev' — o cookie de sessão vai trafegar sem a flag "
                    + "Secure. Defina COOKIE_SECURE=true em produção (HTTPS).");
        }
        if (frontendOrigin != null && frontendOrigin.contains("localhost")) {
            log.warn("FRONTEND_ORIGIN aponta para localhost fora do profile 'dev' ({}) — o CORS vai rejeitar "
                    + "o frontend real. Defina FRONTEND_ORIGIN com o domínio de produção.", frontendOrigin);
        }
    }
}
