package com.silva.henrique.core_api.service;

import com.silva.henrique.core_api.domain.batch.BatchRepository;
import com.silva.henrique.core_api.domain.event.EventRepository;
import com.silva.henrique.core_api.domain.order.OrderRepository;
import com.silva.henrique.core_api.domain.tickettype.TicketTypeRepository;
import com.silva.henrique.core_api.domain.user.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.List;
import java.util.UUID;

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
