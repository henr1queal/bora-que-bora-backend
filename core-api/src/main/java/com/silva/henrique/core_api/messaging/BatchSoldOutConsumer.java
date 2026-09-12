package com.silva.henrique.core_api.messaging;

import com.silva.henrique.core_api.domain.batch.BatchStatus;
import com.silva.henrique.core_api.service.BatchService;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

import java.util.UUID;

/** Migrado de Kafka pra Redis Streams na Fase 4 — assinado por stream.StreamSubscriptions. */
@Component
public class BatchSoldOutConsumer {

    public static final String STREAM = "stream:batch-sold-out";
    public static final String GROUP = "core-api-batch-rollover";

    private final BatchService batchService;
    private final ObjectMapper objectMapper;

    public BatchSoldOutConsumer(BatchService batchService, ObjectMapper objectMapper) {
        this.batchService = batchService;
        this.objectMapper = objectMapper;
    }

    public void onBatchSoldOut(String jsonMessage) {
        BatchSoldOutMessage message = objectMapper.readValue(jsonMessage, BatchSoldOutMessage.class);
        batchService.rollover(UUID.fromString(message.batchId()), BatchStatus.SOLD_OUT);
    }
}
