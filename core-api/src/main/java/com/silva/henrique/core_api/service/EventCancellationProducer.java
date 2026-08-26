package com.silva.henrique.core_api.service;

import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;

import java.util.Map;
import java.util.UUID;

@Service
public class EventCancellationProducer {

    private static final String TOPIC = "event-cancelled";

    private final KafkaTemplate<String, String> kafkaTemplate;
    private final ObjectMapper objectMapper;

    public EventCancellationProducer(KafkaTemplate<String, String> kafkaTemplate, ObjectMapper objectMapper) {
        this.kafkaTemplate = kafkaTemplate;
        this.objectMapper = objectMapper;
    }

    public void publish(UUID eventId) {
        String payloadJson = objectMapper.writeValueAsString(Map.of("eventId", eventId.toString()));
        kafkaTemplate.send(TOPIC, eventId.toString(), payloadJson);
    }
}
