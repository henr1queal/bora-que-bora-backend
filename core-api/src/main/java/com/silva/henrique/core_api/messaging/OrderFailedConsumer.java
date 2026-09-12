package com.silva.henrique.core_api.messaging;

import com.silva.henrique.core_api.service.BatchService;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

import java.util.UUID;

/**
 * Consome o mesmo stream "order-failed" que o tickets-api consome (grupo próprio — Redis Streams
 * entrega uma cópia da mensagem por consumer group, então os dois processam independentemente).
 * Enquanto o tickets-api devolve a unidade ao contador no Redis, este consumer cuida de reabrir o
 * lote no Postgres quando o esgotamento que a reserva causou não se confirmou de verdade.
 */
@Component
public class OrderFailedConsumer {

    public static final String STREAM = "stream:order-failed";
    public static final String GROUP = "core-api-batch-reopen";

    private final BatchService batchService;
    private final ObjectMapper objectMapper;

    public OrderFailedConsumer(BatchService batchService, ObjectMapper objectMapper) {
        this.batchService = batchService;
        this.objectMapper = objectMapper;
    }

    public void onOrderFailed(String jsonMessage) {
        OrderFailedMessage message = objectMapper.readValue(jsonMessage, OrderFailedMessage.class);
        batchService.reopenIfSoldOutAndNoNewerActive(UUID.fromString(message.batchId()));
    }
}
