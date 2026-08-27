package com.silva.henrique.core_api.web.dto;

import jakarta.validation.constraints.NotBlank;

public record PaymentAccountInput(@NotBlank String walletId) {
}
