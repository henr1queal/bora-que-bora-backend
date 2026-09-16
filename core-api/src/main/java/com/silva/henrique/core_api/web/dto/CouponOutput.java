package com.silva.henrique.core_api.web.dto;

import com.silva.henrique.core_api.domain.coupon.DiscountType;

import java.math.BigDecimal;
import java.util.UUID;

public record CouponOutput(
        UUID id,
        UUID eventId,
        String code,
        DiscountType discountType,
        BigDecimal discountValue,
        Integer maxUses,
        int usesCount,
        boolean active) {
}
