package com.silva.henrique.core_api.web.dto;

import jakarta.validation.constraints.NotBlank;

public record RefreshInput(@NotBlank String refreshToken) {
}
