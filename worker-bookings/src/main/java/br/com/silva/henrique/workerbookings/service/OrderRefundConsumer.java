package br.com.silva.henrique.workerbookings.service;

import br.com.silva.henrique.workerbookings.domain.Order;
import br.com.silva.henrique.workerbookings.domain.OrderRepository;
import br.com.silva.henrique.workerbookings.records.OrderRefundRequestedMessageDTO;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;

import java.util.UUID;

@Service
public class OrderRefundConsumer {

    private static final Logger log = LoggerFactory.getLogger(OrderRefundConsumer.class);

    private final ObjectMapper objectMapper;
    private final OrderRepository orderRepository;
    private final RefundService refundService;

    public OrderRefundConsumer(ObjectMapper objectMapper, OrderRepository orderRepository, RefundService refundService) {
        this.objectMapper = objectMapper;
        this.orderRepository = orderRepository;
        this.refundService = refundService;
    }

    @KafkaListener(topics = "order-refund-requested", groupId = "refund-group-1")
    public void onOrderRefundRequested(String jsonMessage) {
        OrderRefundRequestedMessageDTO message = objectMapper.readValue(jsonMessage, OrderRefundRequestedMessageDTO.class);
        UUID orderId = UUID.fromString(message.orderId());

        Order order = orderRepository.findById(orderId).orElse(null);
        if (order == null) {
            log.warn("Pedido {} não encontrado pra estorno solicitado.", orderId);
            return;
        }
        if (!"PAID".equals(order.getStatus())) {
            log.info("Pedido {} não está mais PAID (status atual: {}) — já processado por outro caminho, ignorando.",
                    orderId, order.getStatus());
            return;
        }

        refundService.refundOne(order);
    }
}
