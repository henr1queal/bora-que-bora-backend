package com.silva.henrique.tickets_api.records;

/** Payload publicado no tópico Kafka "tickets-checkout" — worker-bookings quem persiste e resolve preço. */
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
        String buyerProvince) {
}
