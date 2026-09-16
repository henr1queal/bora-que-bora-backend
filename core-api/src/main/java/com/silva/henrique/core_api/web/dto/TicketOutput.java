package com.silva.henrique.core_api.web.dto;

import com.silva.henrique.core_api.domain.ticket.TicketStatus;

import java.time.Instant;
import java.util.UUID;

public record TicketOutput(
        UUID id,
        UUID orderId,
        UUID eventId,
        int sequenceInOrder,
        String code,
        String holderName,
        TicketStatus status,
        Instant usedAt,
        Instant transferredAt,
        // Nunca expor holderUserId (ID de outra conta) — só o booleano já resolvido pelo backend.
        boolean mine) {
}
