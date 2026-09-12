package com.silva.henrique.tickets_api.records;

/**
 * Espelha o payload publicado pelo worker-bookings no tópico Kafka "order-failed" — pedido que não
 * resultou em venda (pagamento falhou/expirou, ou evento foi cancelado com o pedido ainda PENDING).
 * O estoque reservado na hora do booking precisa voltar pro contador do lote no Redis.
 */
public record OrderFailedMessageDTO(String orderId, String batchId, Integer quantity) {
}
