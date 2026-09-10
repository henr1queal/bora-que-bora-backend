package com.silva.henrique.tickets_api.records;

import java.time.Instant;

public record ReservationResponseDTO(String reservationId, String batchId, Integer quantity, Instant expiresAt) {
}
