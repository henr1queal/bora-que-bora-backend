package com.silva.henrique.core_api.web.dto;

import com.silva.henrique.core_api.domain.walletverification.WalletVerificationStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record WalletVerificationOutput(
        UUID id,
        BigDecimal amount,
        WalletVerificationStatus status,
        String checkoutUrl,
        String failureReason,
        Instant createdAt,
        Instant paidAt) {
}
