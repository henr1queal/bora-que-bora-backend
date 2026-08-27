package com.silva.henrique.tickets_api.records;

import jakarta.validation.constraints.NotBlank;

public record CheckoutRequestDTO(
        @NotBlank(message = "reservationId cannot be empty.") String reservationId,
        @NotBlank(message = "userId cannot be empty.") String userId,
        @NotBlank(message = "paymentToken cannot be empty.") String paymentToken) {
}
