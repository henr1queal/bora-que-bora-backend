package com.silva.henrique.core_api.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ResetPasswordInput(@NotBlank String token, @NotBlank @Size(min = 8) String newPassword) {
}
