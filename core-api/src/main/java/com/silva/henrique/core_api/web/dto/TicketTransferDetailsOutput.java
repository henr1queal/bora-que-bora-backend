package com.silva.henrique.core_api.web.dto;

import com.silva.henrique.core_api.domain.ticket.TicketTransferStatus;

public record TicketTransferDetailsOutput(
        String eventName,
        String ticketTypeName,
        String recipientEmail,
        boolean recipientHasAccount,
        TicketTransferStatus status,
        boolean expired,
        boolean canAccept) {
}
