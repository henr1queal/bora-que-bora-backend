package com.silva.henrique.core_api.messaging;

import com.silva.henrique.core_api.domain.batch.BatchStatus;
import com.silva.henrique.core_api.service.BatchService;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

import java.util.UUID;

@Component
public class BatchSoldOutConsumer {

    private final BatchService batchService;
    private final ObjectMapper objectMapper;

    public BatchSoldOutConsumer(BatchService batchService, ObjectMapper objectMapper) {
        this.batchService = batchService;
        this.objectMapper = objectMapper;
    }

    @KafkaListener(topics = "batch-sold-out")
    public void onBatchSoldOut(String jsonMessage) {
        BatchSoldOutMessage message = objectMapper.readValue(jsonMessage, BatchSoldOutMessage.class);
        batchService.rollover(UUID.fromString(message.batchId()), BatchStatus.SOLD_OUT);
    }
}
