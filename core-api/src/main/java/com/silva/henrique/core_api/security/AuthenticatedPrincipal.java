package com.silva.henrique.core_api.security;

import com.silva.henrique.core_api.domain.user.UserRole;

import java.util.UUID;

/** Principal populado a partir das claims do JWT (sub=userId, companyId opcional, role). */
public record AuthenticatedPrincipal(UUID userId, UUID companyId, UserRole role) {
}
