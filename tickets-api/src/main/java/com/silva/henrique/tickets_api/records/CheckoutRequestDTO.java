package com.silva.henrique.tickets_api.records;

import jakarta.validation.constraints.NotBlank;

public record CheckoutRequestDTO(@NotBlank(message = "eventId cannot be empty.") String eventId,
                                 @NotBlank(message = "eventId cannot be empty.") String seatId,
                                 @NotBlank(message = "userId cannot be empty.") String userId,
                                 @NotBlank(message = "creditCardData cannot be empty.") String credCardData) {
}
