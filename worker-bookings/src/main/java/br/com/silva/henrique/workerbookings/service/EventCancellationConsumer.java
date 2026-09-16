package br.com.silva.henrique.workerbookings.service;

import br.com.silva.henrique.workerbookings.domain.Order;
import br.com.silva.henrique.workerbookings.domain.OrderRepository;
import br.com.silva.henrique.workerbookings.records.EventCancelledMessageDTO;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Migrado de Kafka pra Redis Streams na Fase 4 — assinado por stream.StreamSubscriptions. */
@Service
public class EventCancellationConsumer {

    public static final String STREAM = "stream:event-cancelled";
    public static final String GROUP = "cancellation-group-1";

    private static final Logger log = LoggerFactory.getLogger(EventCancellationConsumer.class);
    private static final List<String> REFUNDABLE_STATUSES = List.of("PENDING", "PAID");

    private final ObjectMapper objectMapper;
    private final OrderRepository orderRepository;
    private final RefundService refundService;
    private final OrderFailedProducer orderFailedProducer;
    private final EventCancellationNotificationService notificationService;

    public EventCancellationConsumer(ObjectMapper objectMapper, OrderRepository orderRepository,
                                      RefundService refundService, OrderFailedProducer orderFailedProducer,
                                      EventCancellationNotificationService notificationService) {
        this.objectMapper = objectMapper;
        this.orderRepository = orderRepository;
        this.refundService = refundService;
        this.orderFailedProducer = orderFailedProducer;
        this.notificationService = notificationService;
    }

    public void onEventCancelled(String jsonMessage) {
        EventCancelledMessageDTO message = objectMapper.readValue(jsonMessage, EventCancelledMessageDTO.class);
        UUID eventId = UUID.fromString(message.eventId());

        List<Order> affected = orderRepository.findByEventIdAndStatusIn(eventId, REFUNDABLE_STATUSES);
        log.info("Evento {} cancelado — processando {} pedido(s).", eventId, affected.size());

        // Coleta o resultado de cada pedido (status final já refletido no próprio Order) pra
        // notificar depois de uma vez só — 1 e-mail por comprador + 1 resumo pra produtora, em vez
        // de um e-mail por pedido (ver EventCancellationNotificationService).
        List<Order> processedOrders = new ArrayList<>();
        for (Order order : affected) {
            // PENDING nunca foi cobrado (só vira PAID via webhook da Asaas) — não faz sentido estornar
            // um pagamento que não existe. Cada chamada é independente: uma falha não impede as demais.
            if ("PENDING".equals(order.getStatus())) {
                if (cancelPendingOrder(order)) {
                    processedOrders.add(order);
                }
            } else {
                refundService.refundForEventCancellation(order);
                processedOrders.add(order);
            }
        }

        notificationService.notifyAffected(eventId, processedOrders);
    }

    private boolean cancelPendingOrder(Order order) {
        if (orderRepository.markCancelledIfPending(order.getId()) == 0) {
            log.info("Pedido {} não está mais PENDING (provavelmente o webhook da Asaas confirmou o " +
                    "pagamento nesse meio-tempo) — não cancelo, deixo o outro caminho tratar.", order.getId());
            return false;
        }
        // markCancelledIfPending é um UPDATE direto no banco — não reflete sozinho no objeto Java já
        // carregado. Setamos aqui só pra notificationService.notifyAffected enxergar o status certo.
        order.setStatus("CANCELLED");
        orderFailedProducer.publish(order.getId(), order.getBatchId(), order.getQuantity());
        log.info("Pedido {} cancelado (evento cancelado, pedido nunca foi cobrado) — estoque liberado.", order.getId());
        return true;
    }
}
