package com.silva.henrique.core_api.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ChangePasswordInput(
        @NotBlank String currentPassword,
        @NotBlank @Size(min = 8) String newPassword) {
}
