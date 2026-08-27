package com.silva.henrique.core_api.web.dto;

import com.silva.henrique.core_api.payment.asaas.AsaasCompanyType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

public record PaymentAccountInput(
        AsaasCompanyType companyType,
        @NotBlank String mobilePhone,
        @NotNull BigDecimal incomeValue,
        @NotBlank String address,
        @NotBlank String addressNumber,
        @NotBlank String province,
        @NotBlank String postalCode) {
}
