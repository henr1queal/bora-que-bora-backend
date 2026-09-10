package com.silva.henrique.core_api.messaging;

/** Payload publicado pelo worker-bookings no tópico "order-paid" quando o webhook da Asaas confirma o pagamento. */
public record OrderPaidMessage(String orderId) {
}
