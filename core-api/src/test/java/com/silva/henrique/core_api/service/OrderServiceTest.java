package com.silva.henrique.core_api.service;

import com.silva.henrique.core_api.domain.batch.BatchRepository;
import com.silva.henrique.core_api.domain.event.EventRepository;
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

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.eq;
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
}
