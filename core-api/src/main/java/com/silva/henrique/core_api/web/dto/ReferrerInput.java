package com.silva.henrique.core_api.web.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

public record ReferrerInput(
        @NotBlank String name,
        @NotBlank @Email String email,
        @NotNull @DecimalMin("0.01") @DecimalMax("100") BigDecimal commissionPercentage,
        @NotNull Boolean active) {
}
