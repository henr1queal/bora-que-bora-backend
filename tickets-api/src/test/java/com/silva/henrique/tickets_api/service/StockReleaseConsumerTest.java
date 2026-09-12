package com.silva.henrique.tickets_api.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import tools.jackson.databind.ObjectMapper;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class StockReleaseConsumerTest {

    @Mock
    private ReservationService reservationService;

    private final ObjectMapper objectMapper = new ObjectMapper();

    private String message(String orderId, String batchId, int quantity) {
        return """
                {"orderId": "%s", "batchId": "%s", "quantity": %d}
                """.formatted(orderId, batchId, quantity);
    }

    @Test
    void mensagemValida_chamaReleaseStockComOsMesmosDados() {
        StockReleaseConsumer consumer = new StockReleaseConsumer(objectMapper, reservationService);
        when(reservationService.releaseStock("order-1", "batch-1", 3)).thenReturn(true);

        consumer.consumeMessage(message("order-1", "batch-1", 3));

        verify(reservationService).releaseStock("order-1", "batch-1", 3);
    }

    @Test
    void reentregaJaProcessada_naoQuebraMesmoRetornandoFalse() {
        StockReleaseConsumer consumer = new StockReleaseConsumer(objectMapper, reservationService);
        when(reservationService.releaseStock("order-1", "batch-1", 3)).thenReturn(false);

        consumer.consumeMessage(message("order-1", "batch-1", 3));

        verify(reservationService).releaseStock("order-1", "batch-1", 3);
    }
}
