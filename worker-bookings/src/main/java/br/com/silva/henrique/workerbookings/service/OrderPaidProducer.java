package br.com.silva.henrique.workerbookings.service;

import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;

import java.util.Map;
import java.util.UUID;

/** Avisa o core-api (dono de Ticket/Company/CompanyMember) que pode gerar os ingressos do pedido. */
@Service
public class OrderPaidProducer {

    private static final String TOPIC = "order-paid";

    private final KafkaTemplate<String, String> kafkaTemplate;
    private final ObjectMapper objectMapper;

    public OrderPaidProducer(KafkaTemplate<String, String> kafkaTemplate, ObjectMapper objectMapper) {
        this.kafkaTemplate = kafkaTemplate;
        this.objectMapper = objectMapper;
    }

    public void publish(UUID orderId) {
        String payloadJson = objectMapper.writeValueAsString(Map.of("orderId", orderId.toString()));
        kafkaTemplate.send(TOPIC, orderId.toString(), payloadJson);
    }
}
