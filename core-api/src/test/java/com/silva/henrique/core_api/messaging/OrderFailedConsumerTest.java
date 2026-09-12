package com.silva.henrique.core_api.messaging;

import com.silva.henrique.core_api.service.BatchService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import tools.jackson.databind.ObjectMapper;

import java.util.UUID;

import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class OrderFailedConsumerTest {

    @Mock
    private BatchService batchService;

    private final ObjectMapper objectMapper = new ObjectMapper();

    private String message(String orderId, String batchId, int quantity) {
        return """
                {"orderId": "%s", "batchId": "%s", "quantity": %d}
                """.formatted(orderId, batchId, quantity);
    }

    @Test
    void mensagemValida_pedeReaberturaDoLoteDoPayload() {
        OrderFailedConsumer consumer = new OrderFailedConsumer(batchService, objectMapper);
        UUID batchId = UUID.randomUUID();

        consumer.onOrderFailed(message("order-1", batchId.toString(), 1));

        verify(batchService).reopenIfSoldOutAndNoNewerActive(batchId);
    }
}
