package com.silva.henrique.core_api.service;

import com.silva.henrique.core_api.stream.RedisStreamProducer;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;

import java.util.Map;
import java.util.UUID;

/** Migrado de Kafka pra Redis Streams na Fase 4. */
@Service
public class EventCancellationProducer {

    private static final String STREAM = "stream:event-cancelled";

    private final RedisStreamProducer streamProducer;
    private final ObjectMapper objectMapper;

    public EventCancellationProducer(RedisStreamProducer streamProducer, ObjectMapper objectMapper) {
        this.streamProducer = streamProducer;
        this.objectMapper = objectMapper;
    }

    public void publish(UUID eventId) {
        String payloadJson = objectMapper.writeValueAsString(Map.of("eventId", eventId.toString()));
        streamProducer.publish(STREAM, payloadJson);
    }
}
