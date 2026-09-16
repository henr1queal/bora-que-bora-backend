package com.silva.henrique.core_api.web.dto;

import java.math.BigDecimal;

public record EventStatsOutput(
        long ticketsSold,
        long ordersPaid,
        long ordersPending,
        BigDecimal amountReceived,
        BigDecimal amountPending,
        long ordersWithCoupon,
        BigDecimal totalDiscountAmount) {
}
