package com.silva.henrique.core_api.web.dto;

import java.util.UUID;

public record AuthOutput(
        UUID userId,
        String name,
        String email,
        UUID companyId) {
}
