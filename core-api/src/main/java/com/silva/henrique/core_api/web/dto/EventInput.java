package com.silva.henrique.core_api.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.time.Instant;

public record EventInput(
        @NotBlank String name,
        String description,
        String venueAddress,
        @NotNull Instant startsAt) {
}
