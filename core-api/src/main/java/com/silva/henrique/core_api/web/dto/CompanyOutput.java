package com.silva.henrique.core_api.web.dto;

import java.util.UUID;

public record CompanyOutput(
        UUID id,
        UUID ownerUserId,
        String name,
        String document,
        String contactEmail,
        String contactPhone,
        String about,
        String asaasWalletId,
        java.time.Instant walletVerifiedAt) {
}
