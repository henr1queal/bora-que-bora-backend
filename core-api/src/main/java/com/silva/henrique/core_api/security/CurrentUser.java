package com.silva.henrique.core_api.security;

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
