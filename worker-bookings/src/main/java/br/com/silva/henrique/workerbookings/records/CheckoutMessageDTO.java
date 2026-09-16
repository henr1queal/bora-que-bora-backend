package br.com.silva.henrique.workerbookings.records;

import java.util.List;

/** Espelha o payload publicado pelo tickets-api no stream "tickets-checkout". */
public record CheckoutMessageDTO(
        String orderRequestId,
        String eventId,
        String ticketTypeId,
        String batchId,
        Integer quantity,
        String userId,
        String buyerName,
        String buyerEmail,
        String buyerCpfCnpj,
        String buyerPhone,
        String buyerAddress,
        String buyerAddressNumber,
        String buyerPostalCode,
        String buyerProvince,
        List<String> holderNames,
        String couponCode,
        String referrerCode) {
}
