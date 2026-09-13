package com.silva.henrique.core_api.security;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import java.util.Arrays;

/**
 * Aviso de startup (não bloqueia a subida) quando configuração claramente de dev sobrevive fora do
 * profile "dev" — COOKIE_SECURE=false deixaria o cookie de sessão sem a flag Secure, FRONTEND_ORIGIN
 * apontando pra localhost faria o CORS rejeitar o frontend real, e credenciais SMTP ausentes fariam
 * todo e-mail falhar silenciosamente (EmailService nunca propaga erro de envio, de propósito).
 */
@Component
public class ProductionConfigValidator {

    private static final Logger log = LoggerFactory.getLogger(ProductionConfigValidator.class);

    public ProductionConfigValidator(Environment environment,
                                      @Value("${security.cookie.secure}") boolean cookieSecure,
                                      @Value("${security.cookie.domain}") String cookieDomain,
                                      @Value("${app.frontend-origin}") String frontendOrigin,
                                      @Value("${spring.mail.username}") String mailUsername,
                                      @Value("${spring.mail.password}") String mailPassword) {
        boolean devProfile = Arrays.asList(environment.getActiveProfiles()).contains("dev");
        checkAndWarn(devProfile, cookieSecure, cookieDomain, frontendOrigin, mailUsername, mailPassword);
    }

    static void checkAndWarn(boolean devProfile, boolean cookieSecure, String cookieDomain, String frontendOrigin,
                              String mailUsername, String mailPassword) {
        if (devProfile) {
            return;
        }
        if (!cookieSecure) {
            log.warn("COOKIE_SECURE=false fora do profile 'dev' — o cookie de sessão vai trafegar sem a flag "
                    + "Secure. Defina COOKIE_SECURE=true em produção (HTTPS).");
        }
        if (isBlank(cookieDomain) && frontendOrigin != null && !frontendOrigin.contains("localhost")) {
            log.warn("COOKIE_DOMAIN vazio fora do profile 'dev' — se o frontend rodar num subdomínio "
                    + "diferente do core-api (ex: seudominio.com vs api.seudominio.com), o cookie de sessão "
                    + "fica preso ao domínio de quem o emitiu e nunca chega no servidor do frontend (Server "
                    + "Actions do Next.js ficam sem token — sintoma: 401 só ao comprar/reservar, resto do "
                    + "site funciona normal). Defina COOKIE_DOMAIN=\".seudominio.com\" se for esse o caso.");
        }
        if (frontendOrigin != null && frontendOrigin.contains("localhost")) {
            log.warn("FRONTEND_ORIGIN aponta para localhost fora do profile 'dev' ({}) — o CORS vai rejeitar "
                    + "o frontend real. Defina FRONTEND_ORIGIN com o domínio de produção.", frontendOrigin);
        }
        if (isBlank(mailUsername) || isBlank(mailPassword)) {
            log.warn("BREVO_SMTP_USERNAME/BREVO_SMTP_PASSWORD ausentes fora do profile 'dev' — todo e-mail "
                    + "(aprovação/recusa de evento, confirmação de compra, estorno, convite de equipe) vai "
                    + "falhar silenciosamente. Defina as duas variáveis antes de ir pra produção.");
        }
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
