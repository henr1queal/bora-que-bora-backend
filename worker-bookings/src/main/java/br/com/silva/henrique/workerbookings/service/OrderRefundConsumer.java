package br.com.silva.henrique.workerbookings.service;

import br.com.silva.henrique.workerbookings.domain.Order;
import br.com.silva.henrique.workerbookings.domain.OrderRepository;
import br.com.silva.henrique.workerbookings.records.OrderRefundRequestedMessageDTO;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;

import java.util.UUID;

/** Migrado de Kafka pra Redis Streams na Fase 4 — assinado por stream.StreamSubscriptions. */
@Service
public class OrderRefundConsumer {

    public static final String STREAM = "stream:order-refund-requested";
    public static final String GROUP = "refund-group-1";

    private static final Logger log = LoggerFactory.getLogger(OrderRefundConsumer.class);

    private final ObjectMapper objectMapper;
    private final OrderRepository orderRepository;
    private final RefundService refundService;

    public OrderRefundConsumer(ObjectMapper objectMapper, OrderRepository orderRepository, RefundService refundService) {
        this.objectMapper = objectMapper;
        this.orderRepository = orderRepository;
        this.refundService = refundService;
    }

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
