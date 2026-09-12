package com.silva.henrique.core_api.web.dto;

import com.silva.henrique.core_api.domain.user.UserRole;
import com.silva.henrique.core_api.domain.user.UserStatus;

import java.time.Instant;
import java.util.UUID;

public record UserAdminOutput(
        UUID id,
        String name,
        String email,
        UserRole role,
        UserStatus status,
        Instant createdAt) {
}
