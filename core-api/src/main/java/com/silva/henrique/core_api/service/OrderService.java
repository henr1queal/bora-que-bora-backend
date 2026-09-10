package com.silva.henrique.core_api.service;

import com.silva.henrique.core_api.domain.event.Event;
import com.silva.henrique.core_api.domain.order.Order;
import com.silva.henrique.core_api.domain.order.OrderRepository;
import com.silva.henrique.core_api.domain.user.User;
import com.silva.henrique.core_api.domain.user.UserRepository;
import com.silva.henrique.core_api.web.dto.OrderOutput;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import static org.springframework.http.HttpStatus.CONFLICT;
import static org.springframework.http.HttpStatus.NOT_FOUND;

@Service
public class OrderService {

    private final OrderRepository orderRepository;
    private final EventService eventService;
    private final UserRepository userRepository;
    private final OrderRefundProducer orderRefundProducer;
    private final TicketService ticketService;

    public OrderService(OrderRepository orderRepository, EventService eventService, UserRepository userRepository,
                         OrderRefundProducer orderRefundProducer, TicketService ticketService) {
        this.orderRepository = orderRepository;
        this.eventService = eventService;
        this.userRepository = userRepository;
        this.orderRefundProducer = orderRefundProducer;
        this.ticketService = ticketService;
    }

    public Page<OrderOutput> listMine(UUID buyerUserId, Pageable pageable) {
        return orderRepository.findByBuyerUserIdOrderByCreatedAtDesc(buyerUserId, pageable)
                .map(order -> toOutput(order, null, null));
    }

    /** Visão da produtora: quem comprou ingresso pro evento dela. */
    public Page<OrderOutput> listByEvent(UUID eventId, UUID currentUserCompanyId, Pageable pageable) {
        Event event = eventService.findOrThrow(eventId);
        eventService.requireOwner(event, currentUserCompanyId);

        return orderRepository.findByEventIdOrderByCreatedAtDesc(eventId, pageable)
                .map(order -> {
                    User buyer = userRepository.findById(order.getBuyerUserId()).orElse(null);
                    String name = buyer == null ? null : buyer.getName();
                    String email = buyer == null ? null : buyer.getEmail();
                    return toOutput(order, name, email);
                });
    }

    /**
     * Estorno total, pedido pelo próprio comprador. Prazo: 7 dias da compra, ou até 48h antes do
     * evento se ele acontecer em menos de 7 dias — o que vier primeiro. Fora do prazo, contato manual.
     */
    public void requestRefund(UUID orderId, UUID currentUserId) {
        Order order = orderRepository.findById(orderId)
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Pedido não encontrado."));

        if (!order.getBuyerUserId().equals(currentUserId)) {
            throw new AccessDeniedException("Você não é o dono deste pedido.");
        }
        if (!"PAID".equals(order.getStatus())) {
            throw new ResponseStatusException(CONFLICT, "Só é possível estornar um pedido pago.");
        }

        Event event = eventService.findOrThrow(order.getEventId());
        Instant purchaseDeadline = order.getCreatedAt().plus(7, ChronoUnit.DAYS);
        Instant eventDeadline = event.getStartsAt().minus(48, ChronoUnit.HOURS);
        Instant deadline = eventDeadline.isBefore(purchaseDeadline) ? eventDeadline : purchaseDeadline;

        if (Instant.now().isAfter(deadline)) {
            throw new ResponseStatusException(CONFLICT,
                    "Prazo para cancelamento automático expirado — entre em contato por e-mail.");
        }

        orderRefundProducer.publish(orderId);
        ticketService.cancelForOrder(orderId);
    }

    private OrderOutput toOutput(Order order, String buyerName, String buyerEmail) {
        return new OrderOutput(order.getId(), order.getSourceReservationId(), order.getEventId(),
                order.getTicketTypeId(), order.getBatchId(), order.getQuantity(), order.getUnitPrice(),
                order.getSubtotalAmount(), order.getServiceFeeAmount(), order.getTotalAmount(), order.getStatus(),
                order.getPaymentUrl(), buyerName, buyerEmail, order.getCreatedAt());
    }
}
