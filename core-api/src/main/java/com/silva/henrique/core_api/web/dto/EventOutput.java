package com.silva.henrique.core_api.web.dto;

import com.silva.henrique.core_api.domain.event.EventStatus;

import java.time.Instant;
import java.util.UUID;

public record EventOutput(
        UUID id,
        UUID companyId,
        String name,
        String description,
        String venueAddress,
        Instant startsAt,
        EventStatus status) {
}
