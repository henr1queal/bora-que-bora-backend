package com.silva.henrique.core_api.web.dto;

import com.silva.henrique.core_api.domain.coupon.DiscountType;

import java.math.BigDecimal;

public record CouponValidationOutput(
        boolean valid,
        String message,
        DiscountType discountType,
        BigDecimal discountValue) {
}
