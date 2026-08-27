package br.com.silva.henrique.workerbookings.records;

/** Espelha o payload publicado pelo tickets-api no tópico Kafka "tickets-checkout". */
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
