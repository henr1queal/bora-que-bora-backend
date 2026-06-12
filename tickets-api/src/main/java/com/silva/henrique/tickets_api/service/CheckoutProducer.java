package com.silva.henrique.tickets_api.service;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;

@Service
public class CheckoutProducer {

    @Autowired
    private KafkaTemplate<String, String> kafkaTemplate;

    @Autowired
    private ObjectMapper objectMapper;

    private final static String TOPIC = "tickets-checkout";

    public void sendOrderToQueue(String eventId, Object payload) {
        try {
            String payloadJson = objectMapper.writeValueAsString(payload);
            kafkaTemplate.send(TOPIC, eventId, payloadJson);

            System.out.println("Message sended to kafka: " + payloadJson);
        } catch (RuntimeException e) {
            throw new RuntimeException("Erro ao serializar o payload para o Kafka", e);
        }

    }
}
