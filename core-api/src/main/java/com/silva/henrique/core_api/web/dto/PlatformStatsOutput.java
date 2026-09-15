package com.silva.henrique.core_api.web.dto;

import java.math.BigDecimal;

/** Resumo financeiro da plataforma inteira (só ROOT) — sempre baseado em pedidos PAID. */
public record PlatformStatsOutput(
        long ticketsSold,
        long ordersPaid,
        BigDecimal grossRevenue,
        BigDecimal platformProfit,
        BigDecimal producerPayout) {
}
