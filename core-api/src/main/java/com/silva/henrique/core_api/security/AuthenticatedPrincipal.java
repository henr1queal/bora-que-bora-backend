package com.silva.henrique.core_api.security;

import java.util.UUID;

/** Principal populado a partir das claims do JWT (sub=userId, companyId opcional). */
public record AuthenticatedPrincipal(UUID userId, UUID companyId) {
}
