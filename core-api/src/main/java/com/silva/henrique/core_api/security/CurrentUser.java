package com.silva.henrique.core_api.security;

import com.silva.henrique.core_api.domain.user.UserRole;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.UUID;

public final class CurrentUser {

    private CurrentUser() {
    }

    public static UUID id() {
        return principal().userId();
    }

    /** Pode ser null — nem todo usuário tem empresa. Vem direto da claim do JWT, sem consulta. */
    public static UUID companyId() {
        return principal().companyId();
    }

    /** Lança se quem está chamando não for ROOT — usar no início de todo endpoint/ação administrativa. */
    public static void requireRoot() {
        if (!isRoot()) {
            throw new AccessDeniedException("Ação restrita a administradores.");
        }
    }

    /**
     * Não lança — útil quando ROOT é só *um* dos caminhos válidos (ex: dono OU ROOT). Precisa ser
     * null-safe porque é chamado a partir de endpoints públicos (ex: GET /events/{id} pra evento
     * não publicado): visitante anônimo (ou sessão com access token expirado, que o filtro JWT vê
     * como anônimo) tem principal "anonymousUser" (String), não AuthenticatedPrincipal — um cast
     * direto aqui virava ClassCastException não tratada (500) em vez de simplesmente "não é root".
     */
    public static boolean isRoot() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        return auth instanceof org.springframework.security.authentication.UsernamePasswordAuthenticationToken
                && auth.getPrincipal() instanceof AuthenticatedPrincipal principal
                && principal.role() == UserRole.ROOT;
    }

    /** Para endpoints públicos que também aceitam chamador autenticado (ex: GET /events/{id}). Nunca lança. */
    public static UUID companyIdOrNull() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (!(auth instanceof org.springframework.security.authentication.UsernamePasswordAuthenticationToken)
                || !(auth.getPrincipal() instanceof AuthenticatedPrincipal principal)) {
            return null;
        }
        return principal.companyId();
    }

    /** Para endpoints como /auth/register que precisam saber se já veio um Bearer token válido. Nunca lança. */
    public static boolean isAuthenticated() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        return auth instanceof org.springframework.security.authentication.UsernamePasswordAuthenticationToken
                && auth.getPrincipal() instanceof AuthenticatedPrincipal;
    }

    private static AuthenticatedPrincipal principal() {
        return (AuthenticatedPrincipal) SecurityContextHolder.getContext().getAuthentication().getPrincipal();
    }
}
