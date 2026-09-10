package br.com.silva.henrique.workerbookings.payment.asaas;

import java.util.List;

public record AsaasPaymentListResponse(List<Item> data) {

    public record Item(String id) {
    }
}
