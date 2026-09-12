package com.silva.henrique.core_api.web.dto;

import com.silva.henrique.core_api.domain.user.UserRole;

import java.util.UUID;

public record AuthOutput(
        UUID userId,
        String name,
        String email,
        UUID companyId,
        UserRole role,
        String cpfCnpj,
        String phone,
        String address,
        String addressNumber,
        String postalCode,
        String province) {
}
