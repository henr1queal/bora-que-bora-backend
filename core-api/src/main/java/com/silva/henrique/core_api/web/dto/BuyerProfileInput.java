package com.silva.henrique.core_api.web.dto;

public record BuyerProfileInput(
        String cpfCnpj,
        String phone,
        String address,
        String addressNumber,
        String postalCode,
        String province) {
}
