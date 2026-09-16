package com.silva.henrique.core_api.web.dto;

import java.time.Instant;
import java.util.UUID;

public record TicketCheckinHistoryOutput(
        UUID id,
        String holderName,
        String buyerName,
        int sequenceInOrder,
        Instant usedAt,
        String validatedByName) {
}
