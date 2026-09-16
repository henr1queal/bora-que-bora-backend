package com.silva.henrique.tickets_api.records;

import java.util.List;

/** Payload publicado no stream "tickets-checkout" — worker-bookings quem persiste e resolve preço. */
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
