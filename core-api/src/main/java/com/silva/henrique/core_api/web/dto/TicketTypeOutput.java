package com.silva.henrique.core_api.web.dto;

import java.util.UUID;

public record TicketTypeOutput(
        UUID id,
        UUID eventId,
        String name,
        int displayOrder) {
}
