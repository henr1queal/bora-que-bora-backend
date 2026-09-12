package com.silva.henrique.core_api.messaging;

import com.silva.henrique.core_api.domain.order.Order;
import com.silva.henrique.core_api.domain.order.OrderRepository;
import com.silva.henrique.core_api.service.TicketService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

import java.util.Arrays;
import java.util.List;
import java.util.UUID;

/** Migrado de Kafka pra Redis Streams na Fase 4 — assinado por stream.StreamSubscriptions. */
@Component
public class OrderPaidConsumer {

    public static final String STREAM = "stream:order-paid";
    public static final String GROUP = "core-api-order-paid";

    private static final Logger log = LoggerFactory.getLogger(OrderPaidConsumer.class);

    private final ObjectMapper objectMapper;
    private final OrderRepository orderRepository;
    private final TicketService ticketService;

    public OrderPaidConsumer(ObjectMapper objectMapper, OrderRepository orderRepository, TicketService ticketService) {
        this.objectMapper = objectMapper;
        this.orderRepository = orderRepository;
        this.ticketService = ticketService;
    }

    public void onOrderPaid(String jsonMessage) {
        OrderPaidMessage message = objectMapper.readValue(jsonMessage, OrderPaidMessage.class);
        UUID orderId = UUID.fromString(message.orderId());

        Order order = orderRepository.findById(orderId).orElse(null);
        if (order == null) {
            log.warn("Pedido {} não encontrado pra gerar ingressos.", orderId);
            return;
        }

        ticketService.generateForOrder(orderId, order.getEventId(), order.getTicketTypeId(), order.getBatchId(),
                order.getBuyerUserId(), order.getQuantity(), order.getBuyerCpfCnpj(), parseHolderNames(order));
    }

    /** holderNamesJson pode ser nulo (pedido anterior a esta feature) — TicketService já trata esse caso. */
    private List<String> parseHolderNames(Order order) {
        if (order.getHolderNamesJson() == null || order.getHolderNamesJson().isBlank()) {
            return null;
        }
        try {
            return Arrays.asList(objectMapper.readValue(order.getHolderNamesJson(), String[].class));
        } catch (RuntimeException e) {
            log.warn("Não foi possível interpretar holderNames do pedido {} — ingressos nascerão sem holderName.",
                    order.getId(), e);
            return null;
        }
    }
}
