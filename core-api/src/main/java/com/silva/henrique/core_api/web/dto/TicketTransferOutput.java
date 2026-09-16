package com.silva.henrique.core_api.web.dto;

import com.silva.henrique.core_api.domain.ticket.TicketTransferStatus;

import java.time.Instant;
import java.util.UUID;

public record TicketTransferOutput(
        UUID id,
        UUID originalTicketId,
        String recipientEmail,
        TicketTransferStatus status,
        Instant expiresAt) {
}
