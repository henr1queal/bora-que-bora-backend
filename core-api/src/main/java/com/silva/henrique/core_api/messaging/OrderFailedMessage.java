package com.silva.henrique.core_api.messaging;

/** Payload publicado pelo worker-bookings no stream "order-failed" — pedido que não resultou em venda. */
public record OrderFailedMessage(String orderId, String batchId, Integer quantity) {
}
