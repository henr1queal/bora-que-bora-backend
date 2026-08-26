package com.silva.henrique.tickets_api.records;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record ReservationRequestDTO(
        @NotBlank(message = "eventId cannot be empty.") String eventId,
        @NotBlank(message = "ticketTypeId cannot be empty.") String ticketTypeId,
        @NotNull @Min(1) @Max(20) Integer quantity,
        @NotBlank(message = "userId cannot be empty.") String userId) {
}
