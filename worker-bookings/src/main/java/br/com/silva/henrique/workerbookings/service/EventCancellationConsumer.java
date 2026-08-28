package br.com.silva.henrique.workerbookings.service;

import br.com.silva.henrique.workerbookings.domain.Order;
import br.com.silva.henrique.workerbookings.domain.OrderRepository;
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
    private final RefundService refundService;

    public EventCancellationConsumer(ObjectMapper objectMapper, OrderRepository orderRepository,
                                      RefundService refundService) {
        this.objectMapper = objectMapper;
        this.orderRepository = orderRepository;
        this.refundService = refundService;
    }

    @KafkaListener(topics = "event-cancelled", groupId = "cancellation-group-1")
    public void onEventCancelled(String jsonMessage) {
        EventCancelledMessageDTO message = objectMapper.readValue(jsonMessage, EventCancelledMessageDTO.class);
        UUID eventId = UUID.fromString(message.eventId());

        List<Order> affected = orderRepository.findByEventIdAndStatusIn(eventId, REFUNDABLE_STATUSES);
        log.info("Evento {} cancelado — estornando {} pedido(s).", eventId, affected.size());

        // cada refundOne já é transacional por conta própria — uma falha num pedido não impede os demais
        for (Order order : affected) {
            refundService.refundOne(order);
        }
    }
}
