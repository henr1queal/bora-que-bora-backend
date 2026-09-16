package com.silva.henrique.core_api.web.dto;

import com.silva.henrique.core_api.domain.event.AgeRating;
import com.silva.henrique.core_api.domain.event.BrazilianState;
import com.silva.henrique.core_api.domain.event.EventStatus;

import java.time.Instant;
import java.util.UUID;

public record EventOutput(
        UUID id,
        UUID companyId,
        String name,
        String description,
        BrazilianState state,
        String city,
        String street,
        String imageUrl,
        String imageThumbnailUrl,
        Instant startsAt,
        EventStatus status,
        String rejectionReason,
        boolean gatesOpen,
        AgeRating ageRating,
        int refundCutoffHours,
        boolean holderNameChangeEnabled,
        Integer holderNameChangeCutoffHours,
        Instant endsAt,
        Instant endedAt) {
}
