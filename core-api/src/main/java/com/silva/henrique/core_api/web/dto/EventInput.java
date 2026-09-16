package com.silva.henrique.core_api.web.dto;

import com.silva.henrique.core_api.domain.event.AgeRating;
import com.silva.henrique.core_api.domain.event.BrazilianState;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.time.Instant;

public record EventInput(
        @NotBlank String name,
        String description,
        @NotNull BrazilianState state,
        @NotBlank String city,
        String street,
        @NotNull Instant startsAt,
        @NotNull AgeRating ageRating,
        @NotNull @Min(0) Integer refundCutoffHours,
        @NotNull Boolean holderNameChangeEnabled,
        @Min(0) Integer holderNameChangeCutoffHours,
        Instant endsAt) {
}
