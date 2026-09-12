package com.silva.henrique.tickets_api.service;

import com.silva.henrique.tickets_api.records.OrderFailedMessageDTO;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;

/**
 * Migrado de Kafka pra Redis Streams na Fase 4 — primeiro tópico da migração.
 * Assinado externamente por StreamSubscriptions (não por @PostConstruct aqui: isso rodaria no bean
 * "cru", antes do proxy de AOP ser aplicado, e quebraria @Transactional em consumers que precisam dele).
 */
@Service
public class StockReleaseConsumer {

    public static final String STREAM = "stream:order-failed";
    public static final String GROUP = "stock-release-group-1";

    private static final Logger log = LoggerFactory.getLogger(StockReleaseConsumer.class);

    private final ObjectMapper objectMapper;
    private final ReservationService reservationService;

    public StockReleaseConsumer(ObjectMapper objectMapper, ReservationService reservationService) {
        this.objectMapper = objectMapper;
        this.reservationService = reservationService;
    }

    public void consumeMessage(String jsonMessage) {
        OrderFailedMessageDTO message = objectMapper.readValue(jsonMessage, OrderFailedMessageDTO.class);

        boolean released = reservationService.releaseStock(message.orderId(), message.batchId(), message.quantity());
        if (released) {
            log.info("Estoque devolvido: pedido {} liberou {} unidade(s) do lote {}.",
                    message.orderId(), message.quantity(), message.batchId());
        } else {
            log.info("Pedido {} já tinha liberado estoque antes — ignorando redelivery do Kafka.", message.orderId());
        }
    }
}
