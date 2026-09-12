package br.com.silva.henrique.workerbookings.service;

import br.com.silva.henrique.workerbookings.stream.RedisStreamProducer;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;

import java.util.Map;
import java.util.UUID;

/**
 * Avisa o core-api (dono de Ticket/Company/CompanyMember) que pode gerar os ingressos do pedido.
 * Migrado de Kafka pra Redis Streams na Fase 4.
 */
@Service
public class OrderPaidProducer {

    private static final String STREAM = "stream:order-paid";

    private final RedisStreamProducer streamProducer;
    private final ObjectMapper objectMapper;

    public OrderPaidProducer(RedisStreamProducer streamProducer, ObjectMapper objectMapper) {
        this.streamProducer = streamProducer;
        this.objectMapper = objectMapper;
    }

    public void publish(UUID orderId) {
        String payloadJson = objectMapper.writeValueAsString(Map.of("orderId", orderId.toString()));
        streamProducer.publish(STREAM, payloadJson);
    }
}
