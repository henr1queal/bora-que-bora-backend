package com.silva.henrique.core_api.service;

import com.silva.henrique.core_api.domain.batch.Batch;
import com.silva.henrique.core_api.domain.batch.BatchRepository;
import com.silva.henrique.core_api.domain.event.Event;
import com.silva.henrique.core_api.domain.event.EventRepository;
import com.silva.henrique.core_api.domain.order.Order;
import com.silva.henrique.core_api.domain.order.OrderRepository;
import com.silva.henrique.core_api.domain.tickettype.TicketType;
import com.silva.henrique.core_api.domain.tickettype.TicketTypeRepository;
import com.silva.henrique.core_api.domain.user.User;
import com.silva.henrique.core_api.domain.user.UserRepository;
import com.silva.henrique.core_api.security.CurrentUser;
import com.silva.henrique.core_api.web.dto.EventStatsOutput;
import com.silva.henrique.core_api.web.dto.OrderOutput;
import com.silva.henrique.core_api.web.dto.PlatformStatsOutput;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

import static org.springframework.http.HttpStatus.CONFLICT;
import static org.springframework.http.HttpStatus.NOT_FOUND;

@Service
public class OrderService {

    private final OrderRepository orderRepository;
    private final EventService eventService;
    private final EventRepository eventRepository;
    private final TicketTypeRepository ticketTypeRepository;
    private final BatchRepository batchRepository;
    private final UserRepository userRepository;
    private final OrderRefundProducer orderRefundProducer;
    private final TicketService ticketService;

    public OrderService(OrderRepository orderRepository, EventService eventService, EventRepository eventRepository,
                         TicketTypeRepository ticketTypeRepository, BatchRepository batchRepository,
                         UserRepository userRepository, OrderRefundProducer orderRefundProducer,
                         TicketService ticketService) {
        this.orderRepository = orderRepository;
        this.eventService = eventService;
        this.eventRepository = eventRepository;
        this.ticketTypeRepository = ticketTypeRepository;
        this.batchRepository = batchRepository;
        this.userRepository = userRepository;
        this.orderRefundProducer = orderRefundProducer;
        this.ticketService = ticketService;
    }

    private static final List<String> NEVER_PAID_STATUSES = List.of("FAILED", "CANCELLED");

    public Page<OrderOutput> listMine(UUID buyerUserId, Pageable pageable) {
        Page<Order> orders = orderRepository.findByBuyerUserIdAndStatusNotInOrderByCreatedAtDesc(
                buyerUserId, NEVER_PAID_STATUSES, pageable);
        Names names = loadNames(orders.getContent());
        return orders.map(order -> toOutput(order, null, null, names));
    }

    /** Visão da produtora: quem comprou ingresso pro evento dela. */
    public Page<OrderOutput> listByEvent(UUID eventId, UUID currentUserCompanyId, Pageable pageable) {
        Event event = eventService.findOrThrow(eventId);
        eventService.requireOwnerOrRoot(event, currentUserCompanyId);

        Page<Order> orders = orderRepository.findByEventIdOrderByCreatedAtDesc(eventId, pageable);
        Names names = loadNames(orders.getContent());
        return orders.map(order -> {
            User buyer = userRepository.findById(order.getBuyerUserId()).orElse(null);
            String name = buyer == null ? null : buyer.getName();
            String email = buyer == null ? null : buyer.getEmail();
            return toOutput(order, name, email, names);
        });
    }

    public EventStatsOutput getStats(UUID eventId, UUID currentUserCompanyId) {
        Event event = eventService.findOrThrow(eventId);
        eventService.requireOwnerOrRoot(event, currentUserCompanyId);

        long ticketsSold = 0;
        long ordersPaid = 0;
        long ordersPending = 0;
        BigDecimal amountReceived = BigDecimal.ZERO;
        BigDecimal amountPending = BigDecimal.ZERO;

        for (OrderRepository.EventStatsRow row : orderRepository.aggregateByEventId(eventId)) {
            if ("PAID".equals(row.getStatus())) {
                ticketsSold = row.getTicketCount();
                ordersPaid = row.getOrderCount();
                amountReceived = row.getSubtotalSum();
            } else if ("PENDING".equals(row.getStatus())) {
                ordersPending = row.getOrderCount();
                amountPending = row.getSubtotalSum();
            }
        }
        long ordersWithCoupon = orderRepository.countPaidOrdersWithCoupon(eventId);
        BigDecimal totalDiscountAmount = orderRepository.sumDiscountForPaidOrders(eventId);
        return new EventStatsOutput(ticketsSold, ordersPaid, ordersPending, amountReceived, amountPending,
                ordersWithCoupon, totalDiscountAmount);
    }

    /** Faturamento da plataforma inteira — só ROOT, uma única query agregada (ver OrderRepository). */
    public PlatformStatsOutput getPlatformStats() {
        CurrentUser.requireRoot();
        OrderRepository.PlatformStatsRow row = orderRepository.aggregatePaidGlobal();
        return new PlatformStatsOutput(row.getTicketCount(), row.getOrderCount(), row.getGrossRevenueSum(),
                row.getPlatformProfitSum(), row.getProducerPayoutSum());
    }

    private record Names(Map<UUID, Event> events, Map<UUID, String> ticketTypes, Map<UUID, String> batches) {
    }

    private Names loadNames(List<Order> orders) {
        Map<UUID, Event> events = eventRepository
                .findAllById(orders.stream().map(Order::getEventId).collect(Collectors.toSet())).stream()
                .collect(Collectors.toMap(Event::getId, event -> event));
        Map<UUID, String> ticketTypes = ticketTypeRepository
                .findAllById(orders.stream().map(Order::getTicketTypeId).collect(Collectors.toSet())).stream()
                .collect(Collectors.toMap(TicketType::getId, TicketType::getName));
        Map<UUID, String> batches = batchRepository
                .findAllById(orders.stream().map(Order::getBatchId).collect(Collectors.toSet())).stream()
                .collect(Collectors.toMap(Batch::getId, Batch::getName));
        return new Names(events, ticketTypes, batches);
    }

    /**
     * Estorno total, pedido pelo próprio comprador. Prazo: 7 dias da compra, ou até
     * refundCutoffHours (configurável por evento, default 48h) antes do evento — o que vier
     * primeiro. O piso de 7 dias é o direito de arrependimento (CDC, compra fora de estabelecimento
     * físico) e nunca é reduzido pela produtora — só o lado "proximidade do evento" é ajustável.
     * Fora do prazo, contato manual. Bloqueado incondicionalmente se algum ingresso do pedido já foi
     * validado na portaria — não é uma política configurável, é uma checagem de bom senso.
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
        if (ticketService.hasUsedTicket(orderId)) {
            throw new ResponseStatusException(CONFLICT,
                    "Não é possível estornar: pelo menos um ingresso deste pedido já foi validado na portaria.");
        }
        if (ticketService.hasTransferredTicket(orderId)) {
            throw new ResponseStatusException(CONFLICT,
                    "Não é possível estornar: pelo menos um ingresso deste pedido foi transferido para outra conta.");
        }

        Event event = eventService.findOrThrow(order.getEventId());
        Instant purchaseDeadline = order.getCreatedAt().plus(7, ChronoUnit.DAYS);
        Instant eventDeadline = event.getStartsAt().minus(event.getRefundCutoffHours(), ChronoUnit.HOURS);
        Instant deadline = eventDeadline.isBefore(purchaseDeadline) ? eventDeadline : purchaseDeadline;

        if (Instant.now().isAfter(deadline)) {
            throw new ResponseStatusException(CONFLICT,
                    "Prazo para cancelamento automático expirado — entre em contato por e-mail.");
        }

        orderRefundProducer.publish(orderId);
        ticketService.cancelForOrder(orderId);
    }

    private OrderOutput toOutput(Order order, String buyerName, String buyerEmail, Names names) {
        Event event = names.events().get(order.getEventId());
        return new OrderOutput(order.getId(), order.getSourceReservationId(), order.getEventId(),
                event != null ? event.getName() : null, order.getTicketTypeId(),
                names.ticketTypes().get(order.getTicketTypeId()), order.getBatchId(),
                names.batches().get(order.getBatchId()), order.getQuantity(), order.getUnitPrice(),
                order.getSubtotalAmount(), order.getServiceFeeAmount(), order.getTotalAmount(), order.getStatus(),
                order.getPaymentUrl(), buyerName, buyerEmail, order.getCreatedAt(),
                event != null ? event.getRefundCutoffHours() : null, order.getCouponCode(), order.getDiscountAmount());
    }
}
