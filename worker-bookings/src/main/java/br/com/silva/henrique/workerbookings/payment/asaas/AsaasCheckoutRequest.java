package br.com.silva.henrique.workerbookings.payment.asaas;

import java.math.BigDecimal;
import java.util.List;

public record AsaasCheckoutRequest(
        List<String> billingTypes,
        List<String> chargeTypes,
        Integer minutesToExpire,
        String externalReference,
        Callback callback,
        List<Item> items,
        CustomerData customerData,
        List<Split> splits) {

    public record Callback(String successUrl, String cancelUrl, String expiredUrl) {
    }

    public record Item(String name, String description, int quantity, BigDecimal value) {
    }

    public record CustomerData(String name, String cpfCnpj, String email, String phone, String address,
                                Integer addressNumber, String postalCode, String province, Integer city) {
    }

    public record Split(String walletId, BigDecimal fixedValue) {
    }
}
