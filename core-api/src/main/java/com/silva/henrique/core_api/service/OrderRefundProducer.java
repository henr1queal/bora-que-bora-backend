package com.silva.henrique.core_api.service;

import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;

import java.util.Map;
import java.util.UUID;

@Service
public class OrderRefundProducer {

    private static final String TOPIC = "order-refund-requested";

    private final KafkaTemplate<String, String> kafkaTemplate;
    private final ObjectMapper objectMapper;

    public OrderRefundProducer(KafkaTemplate<String, String> kafkaTemplate, ObjectMapper objectMapper) {
        this.kafkaTemplate = kafkaTemplate;
        this.objectMapper = objectMapper;
    }

    public void publish(UUID orderId) {
        String payloadJson = objectMapper.writeValueAsString(Map.of("orderId", orderId.toString()));
        kafkaTemplate.send(TOPIC, orderId.toString(), payloadJson);
    }
}
