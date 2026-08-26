package br.com.silva.henrique.workerbookings.service;

import br.com.silva.henrique.workerbookings.domain.Order;
import br.com.silva.henrique.workerbookings.domain.OrderRepository;
import br.com.silva.henrique.workerbookings.payment.PaymentGateway;
import br.com.silva.henrique.workerbookings.payment.PaymentResult;
import br.com.silva.henrique.workerbookings.records.EventCancelledMessageDTO;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;

import java.util.List;
import java.util.UUID;

@Service
public class EventCancellationConsumer {

    private static final Logger log = LoggerFactory.getLogger(EventCancellationConsumer.class);
    private static final List<String> REFUNDABLE_STATUSES = List.of("PENDING", "PAID");

    private final ObjectMapper objectMapper;
    private final OrderRepository orderRepository;
    private final PaymentGateway paymentGateway;

    public EventCancellationConsumer(ObjectMapper objectMapper, OrderRepository orderRepository,
                                      PaymentGateway paymentGateway) {
        this.objectMapper = objectMapper;
        this.orderRepository = orderRepository;
        this.paymentGateway = paymentGateway;
    }

    @KafkaListener(topics = "event-cancelled", groupId = "cancellation-group-1")
    public void onEventCancelled(String jsonMessage) {
        EventCancelledMessageDTO message = objectMapper.readValue(jsonMessage, EventCancelledMessageDTO.class);
        UUID eventId = UUID.fromString(message.eventId());

        List<Order> affected = orderRepository.findByEventIdAndStatusIn(eventId, REFUNDABLE_STATUSES);
        log.info("Evento {} cancelado — estornando {} pedido(s).", eventId, affected.size());

        for (Order order : affected) {
            refundOne(order);
        }
    }

    // cada orderRepository.save() já é transacional por conta própria (padrão do Spring Data JPA) —
    // uma falha de estorno num pedido não impede o processamento dos demais
    private void refundOne(Order order) {
        try {
            PaymentResult result = paymentGateway.refund(order.getId(), order.getPaymentReference(), order.getTotalAmount());
            order.setStatus(result.success() ? "REFUNDED" : "REFUND_FAILED");
        } catch (RuntimeException e) {
            log.error("Falha ao estornar pedido {}", order.getId(), e);
            order.setStatus("REFUND_FAILED");
        }
        orderRepository.save(order);
    }
}
