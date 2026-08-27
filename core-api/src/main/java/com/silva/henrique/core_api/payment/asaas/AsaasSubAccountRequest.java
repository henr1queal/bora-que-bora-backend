package com.silva.henrique.core_api.payment.asaas;

import java.math.BigDecimal;

public record AsaasSubAccountRequest(
        String name,
        String email,
        String cpfCnpj,
        String mobilePhone,
        BigDecimal incomeValue,
        String address,
        String addressNumber,
        String province,
        String postalCode) {
}
