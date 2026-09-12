package com.silva.henrique.core_api.web.dto;

import com.silva.henrique.core_api.domain.ticket.TicketStatus;

import java.time.Instant;
import java.util.UUID;

public record DoorControlTicketOutput(
        UUID id,
        String buyerName,
        String buyerCpfCnpj,
        String holderName,
        int sequenceInOrder,
        TicketStatus status,
        Instant usedAt) {
}
