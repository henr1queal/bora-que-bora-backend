package com.silva.henrique.core_api.web.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record OrderOutput(
        UUID id,
        UUID reservationId,
        UUID eventId,
        String eventName,
        UUID ticketTypeId,
        String ticketTypeName,
        UUID batchId,
        String batchName,
        int quantity,
        BigDecimal unitPrice,
        BigDecimal subtotalAmount,
        BigDecimal serviceFeeAmount,
        BigDecimal totalAmount,
        String status,
        String paymentUrl,
        String buyerName,
        String buyerEmail,
        Instant createdAt,
        Integer refundCutoffHours,
        String couponCode,
        BigDecimal discountAmount) {
}
