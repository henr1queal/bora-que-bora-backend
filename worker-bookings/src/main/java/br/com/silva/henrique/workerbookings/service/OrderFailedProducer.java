package br.com.silva.henrique.workerbookings.service;

import br.com.silva.henrique.workerbookings.stream.RedisStreamProducer;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;

import java.util.Map;
import java.util.UUID;

/**
 * Avisa o tickets-api que um pedido não resultou em venda (pagamento falhou/expirou, ou o pedido foi
 * cancelado ainda PENDING) — o estoque reservado na hora do booking precisa voltar pro Redis.
 * Migrado de Kafka pra Redis Streams na Fase 4 — primeiro tópico da migração.
 */
@Service
public class OrderFailedProducer {

    private static final String STREAM = "stream:order-failed";

    private final RedisStreamProducer streamProducer;
    private final ObjectMapper objectMapper;

    public OrderFailedProducer(RedisStreamProducer streamProducer, ObjectMapper objectMapper) {
        this.streamProducer = streamProducer;
        this.objectMapper = objectMapper;
    }

    public void publish(UUID orderId, UUID batchId, int quantity) {
        String payloadJson = objectMapper.writeValueAsString(Map.of(
                "orderId", orderId.toString(),
                "batchId", batchId.toString(),
                "quantity", quantity));
        streamProducer.publish(STREAM, payloadJson);
    }
}
