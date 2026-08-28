package com.silva.henrique.core_api.web.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record OrderOutput(
        UUID id,
        UUID reservationId,
        UUID eventId,
        UUID ticketTypeId,
        UUID batchId,
        int quantity,
        BigDecimal unitPrice,
        BigDecimal subtotalAmount,
        BigDecimal serviceFeeAmount,
        BigDecimal totalAmount,
        String status,
        String paymentUrl,
        String buyerName,
        String buyerEmail,
        Instant createdAt) {
}
