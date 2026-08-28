package com.silva.henrique.core_api.web.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record RegisterInput(
        @NotBlank String name,
        @NotBlank @Email @Pattern(regexp = "^[^+]+$", message = "E-mail não pode conter '+'.") String email,
        @NotBlank @Size(min = 8) String password) {
}
