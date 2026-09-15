package com.silva.henrique.core_api.service;

import com.silva.henrique.core_api.domain.batch.BatchRepository;
import com.silva.henrique.core_api.domain.event.BrazilianState;
import com.silva.henrique.core_api.domain.event.Event;
import com.silva.henrique.core_api.domain.event.EventRepository;
import com.silva.henrique.core_api.domain.order.Order;
import com.silva.henrique.core_api.domain.order.OrderRepository;
import com.silva.henrique.core_api.domain.tickettype.TicketTypeRepository;
import com.silva.henrique.core_api.domain.user.UserRepository;
import com.silva.henrique.core_api.domain.user.UserRole;
import com.silva.henrique.core_api.security.AuthenticatedPrincipal;
import com.silva.henrique.core_api.web.dto.PlatformStatsOutput;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OrderServiceTest {

    @Mock
    private OrderRepository orderRepository;
    @Mock
    private EventService eventService;
    @Mock
    private EventRepository eventRepository;
    @Mock
    private TicketTypeRepository ticketTypeRepository;
    @Mock
    private BatchRepository batchRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private OrderRefundProducer orderRefundProducer;
    @Mock
    private TicketService ticketService;

    private OrderService orderService;

    @BeforeEach
    void setUp() {
        orderService = new OrderService(orderRepository, eventService, eventRepository, ticketTypeRepository,
                batchRepository, userRepository, orderRefundProducer, ticketService);
    }

    private void loginAs(UserRole role) {
        var principal = new AuthenticatedPrincipal(UUID.randomUUID(), null, role);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, List.of()));
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void getPlatformStats_comoRoot_mapeiaAgregacaoDeUmaSoQuery() {
        loginAs(UserRole.ROOT);
        OrderRepository.PlatformStatsRow row = new OrderRepository.PlatformStatsRow() {
            public Long getOrderCount() { return 42L; }
            public Long getTicketCount() { return 100L; }
            public BigDecimal getProducerPayoutSum() { return new BigDecimal("9000.00"); }
            public BigDecimal getPlatformProfitSum() { return new BigDecimal("1000.00"); }
            public BigDecimal getGrossRevenueSum() { return new BigDecimal("10000.00"); }
        };
        when(orderRepository.aggregatePaidGlobal()).thenReturn(row);

        PlatformStatsOutput stats = orderService.getPlatformStats();

        assertThat(stats.ticketsSold()).isEqualTo(100L);
        assertThat(stats.ordersPaid()).isEqualTo(42L);
        assertThat(stats.grossRevenue()).isEqualTo(new BigDecimal("10000.00"));
        assertThat(stats.platformProfit()).isEqualTo(new BigDecimal("1000.00"));
        assertThat(stats.producerPayout()).isEqualTo(new BigDecimal("9000.00"));
    }

    @Test
    void getPlatformStats_semSerRoot_negaAcesso() {
        loginAs(UserRole.USER);

        assertThatThrownBy(() -> orderService.getPlatformStats()).isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void listMine_excluiPedidosFailedECancelled() {
        UUID buyerUserId = UUID.randomUUID();
        Pageable pageable = Pageable.ofSize(20);
        List<String> neverPaid = List.of("FAILED", "CANCELLED");
        when(orderRepository.findByBuyerUserIdAndStatusNotInOrderByCreatedAtDesc(
                eq(buyerUserId), eq(neverPaid), eq(pageable))).thenReturn(Page.empty());

        orderService.listMine(buyerUserId, pageable);

        verify(orderRepository).findByBuyerUserIdAndStatusNotInOrderByCreatedAtDesc(buyerUserId, neverPaid, pageable);
    }

    private Order paidOrderOf(UUID buyerUserId, UUID eventId, Instant createdAt) {
        Order order = new Order();
        ReflectionTestUtils.setField(order, "id", UUID.randomUUID());
        ReflectionTestUtils.setField(order, "buyerUserId", buyerUserId);
        ReflectionTestUtils.setField(order, "eventId", eventId);
        ReflectionTestUtils.setField(order, "status", "PAID");
        ReflectionTestUtils.setField(order, "createdAt", createdAt);
        return order;
    }

    private Event eventStartingAt(Instant startsAt) {
        Event event = new Event(UUID.randomUUID(), "Show Teste", "<p>x</p>", BrazilianState.AL, "Maceió", "Rua X",
                startsAt);
        ReflectionTestUtils.setField(event, "id", UUID.randomUUID());
        return event;
    }

    @Test
    void requestRefund_ingressoJaValidadoNaPortaria_rejeitaComConflitoAntesDeCheckarPrazo() {
        UUID buyerUserId = UUID.randomUUID();
        Order order = paidOrderOf(buyerUserId, UUID.randomUUID(), Instant.now());
        when(orderRepository.findById(order.getId())).thenReturn(Optional.of(order));
        when(ticketService.hasUsedTicket(order.getId())).thenReturn(true);

        assertThatThrownBy(() -> orderService.requestRefund(order.getId(), buyerUserId))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("validado");

        verify(eventService, never()).findOrThrow(any());
        verify(orderRefundProducer, never()).publish(any());
    }

    @Test
    void requestRefund_dentroDoPrazoPadrao_publicaEstornoECancelaTickets() {
        UUID buyerUserId = UUID.randomUUID();
        Event event = eventStartingAt(Instant.now().plus(30, ChronoUnit.DAYS));
        Order order = paidOrderOf(buyerUserId, event.getId(), Instant.now());
        when(orderRepository.findById(order.getId())).thenReturn(Optional.of(order));
        lenient().when(ticketService.hasUsedTicket(order.getId())).thenReturn(false);
        when(eventService.findOrThrow(event.getId())).thenReturn(event);

        orderService.requestRefund(order.getId(), buyerUserId);

        verify(orderRefundProducer).publish(order.getId());
        verify(ticketService).cancelForOrder(order.getId());
    }

    @Test
    void requestRefund_cutoffCustomizadoMaisRestritivo_rejeitaMesmoDentroDos7DiasDaCompra() {
        UUID buyerUserId = UUID.randomUUID();
        // Evento em 5 dias, mas a produtora configurou cutoff de 240h (10 dias) — mais restritivo
        // que o padrão de 48h, então o prazo já venceu mesmo a compra tendo sido feita agora.
        Event event = eventStartingAt(Instant.now().plus(5, ChronoUnit.DAYS));
        event.setRefundCutoffHours(240);
        Order order = paidOrderOf(buyerUserId, event.getId(), Instant.now());
        when(orderRepository.findById(order.getId())).thenReturn(Optional.of(order));
        lenient().when(ticketService.hasUsedTicket(order.getId())).thenReturn(false);
        when(eventService.findOrThrow(event.getId())).thenReturn(event);

        assertThatThrownBy(() -> orderService.requestRefund(order.getId(), buyerUserId))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("Prazo");
        verify(orderRefundProducer, never()).publish(any());
    }

    /**
     * O piso legal de 7 dias (CDC, direito de arrependimento) nunca é substituído por um cutoff
     * mais permissivo configurado pela produtora — evento longe, cutoff 0h, mas compra feita há 8
     * dias já estourou o prazo de 7 dias mesmo assim.
     */
    @Test
    void requestRefund_cutoffPermissivoMasCompraForaDosSeteDias_respeitaOPisoLegal() {
        UUID buyerUserId = UUID.randomUUID();
        Event event = eventStartingAt(Instant.now().plus(60, ChronoUnit.DAYS));
        event.setRefundCutoffHours(0);
        Order order = paidOrderOf(buyerUserId, event.getId(), Instant.now().minus(8, ChronoUnit.DAYS));
        when(orderRepository.findById(order.getId())).thenReturn(Optional.of(order));
        lenient().when(ticketService.hasUsedTicket(order.getId())).thenReturn(false);
        when(eventService.findOrThrow(event.getId())).thenReturn(event);

        assertThatThrownBy(() -> orderService.requestRefund(order.getId(), buyerUserId))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("Prazo");
        verify(orderRefundProducer, never()).publish(any());
    }
}
