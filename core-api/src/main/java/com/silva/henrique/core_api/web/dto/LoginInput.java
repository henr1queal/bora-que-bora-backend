package com.silva.henrique.core_api.web.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

public record LoginInput(
        @NotBlank @Email String email,
        @NotBlank String password) {
}
