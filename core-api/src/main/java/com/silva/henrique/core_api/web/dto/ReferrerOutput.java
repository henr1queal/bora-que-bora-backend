package com.silva.henrique.core_api.web.dto;

import java.math.BigDecimal;
import java.util.UUID;

public record ReferrerOutput(
        UUID id,
        UUID eventId,
        String name,
        String email,
        BigDecimal commissionPercentage,
        String code,
        boolean active,
        long paidOrders,
        BigDecimal totalCommissionAmount) {
}
