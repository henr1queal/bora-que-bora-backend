package com.silva.henrique.core_api.web.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;

public record TicketTypeInput(
        @NotBlank String name,
        @Min(0) int displayOrder) {
}
