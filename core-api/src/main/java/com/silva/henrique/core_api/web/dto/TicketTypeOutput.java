package com.silva.henrique.core_api.web.dto;

import com.silva.henrique.core_api.domain.tickettype.TicketTypeStatus;

import java.util.UUID;

public record TicketTypeOutput(
        UUID id,
        UUID eventId,
        String name,
        int displayOrder,
        TicketTypeStatus status) {
}
