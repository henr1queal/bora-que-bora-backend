package com.silva.henrique.core_api.web.dto;

import com.silva.henrique.core_api.domain.batch.BatchStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record BatchOutput(
        UUID id,
        UUID ticketTypeId,
        String name,
        int sequence,
        BigDecimal price,
        int quantityTotal,
        int quantityAvailable,
        BatchStatus status,
        Instant startsAt,
        Instant endsAt) {
}
