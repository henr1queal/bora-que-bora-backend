package com.silva.henrique.core_api.web.dto;

import com.silva.henrique.core_api.domain.ticket.TicketStatus;

import java.time.Instant;

/** Só consulta — nunca valida (ver TicketController.lookupByCode / checkin). */
public record TicketLookupOutput(
        String holderName,
        String buyerName,
        String ticketTypeName,
        TicketStatus status,
        Instant usedAt,
        int sequenceInOrder,
        int totalInOrder,
        Instant transferredAt) {
}
