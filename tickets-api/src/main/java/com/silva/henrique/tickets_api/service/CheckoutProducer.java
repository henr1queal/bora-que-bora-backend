package com.silva.henrique.tickets_api.service;

import com.silva.henrique.tickets_api.records.BatchSoldOutEventDTO;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;

import java.util.concurrent.TimeUnit;

@Service
public class CheckoutProducer {

    private static final Logger log = LoggerFactory.getLogger(CheckoutProducer.class);
    private static final String CHECKOUT_TOPIC = "tickets-checkout";
    private static final String BATCH_SOLD_OUT_TOPIC = "batch-sold-out";

    private final KafkaTemplate<String, String> kafkaTemplate;
    private final ObjectMapper objectMapper;

    public CheckoutProducer(KafkaTemplate<String, String> kafkaTemplate, ObjectMapper objectMapper) {
        this.kafkaTemplate = kafkaTemplate;
        this.objectMapper = objectMapper;
    }

    /** Bloqueia até o ack do broker — quem chama só pode considerar a mensagem entregue depois que isso retorna sem erro. */
    public void sendOrderToQueue(String eventId, Object payload) {
        send(CHECKOUT_TOPIC, eventId, payload);
    }

    public void sendBatchSoldOut(BatchSoldOutEventDTO event) {
        send(BATCH_SOLD_OUT_TOPIC, event.batchId(), event);
    }

    private void send(String topic, String key, Object payload) {
        String payloadJson = objectMapper.writeValueAsString(payload);
        try {
            kafkaTemplate.send(topic, key, payloadJson).get(5, TimeUnit.SECONDS);
        } catch (Exception e) {
            throw new IllegalStateException("Falha ao publicar mensagem no tópico " + topic, e);
        }
        log.info("Mensagem publicada no tópico {}: {}", topic, payloadJson);
    }
}
