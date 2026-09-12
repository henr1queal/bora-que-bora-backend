package com.silva.henrique.tickets_api.service;

import com.silva.henrique.tickets_api.records.BatchSoldOutEventDTO;
import com.silva.henrique.tickets_api.stream.RedisStreamProducer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;

/** Migrado de Kafka pra Redis Streams na Fase 4. */
@Service
public class CheckoutProducer {

    private static final Logger log = LoggerFactory.getLogger(CheckoutProducer.class);
    private static final String CHECKOUT_STREAM = "stream:tickets-checkout";
    private static final String BATCH_SOLD_OUT_STREAM = "stream:batch-sold-out";

    private final RedisStreamProducer streamProducer;
    private final ObjectMapper objectMapper;

    public CheckoutProducer(RedisStreamProducer streamProducer, ObjectMapper objectMapper) {
        this.streamProducer = streamProducer;
        this.objectMapper = objectMapper;
    }

    /** XADD é síncrono (bloqueia até o Redis confirmar) — quem chama só considera a mensagem entregue depois que isso retorna sem erro. */
    public void sendOrderToQueue(String eventId, Object payload) {
        send(CHECKOUT_STREAM, eventId, payload);
    }

    public void sendBatchSoldOut(BatchSoldOutEventDTO event) {
        send(BATCH_SOLD_OUT_STREAM, event.batchId(), event);
    }

    private void send(String streamKey, String key, Object payload) {
        String payloadJson = objectMapper.writeValueAsString(payload);
        streamProducer.publish(streamKey, payloadJson);
        // nunca logar o payload inteiro aqui — CheckoutMessageDTO carrega PII do comprador (nome, e-mail,
        // CPF, endereço). A key já é suficiente pra correlacionar (eventId/batchId) sem expor dado pessoal.
        log.info("Mensagem publicada no stream {} (key={}).", streamKey, key);
    }
}
