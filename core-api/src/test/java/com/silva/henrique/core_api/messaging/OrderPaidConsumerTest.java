package com.silva.henrique.core_api.messaging;

import com.silva.henrique.core_api.domain.order.Order;
import com.silva.henrique.core_api.domain.order.OrderRepository;
import com.silva.henrique.core_api.service.TicketService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import tools.jackson.databind.ObjectMapper;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OrderPaidConsumerTest {

    @Mock
    private OrderRepository orderRepository;

    @Mock
    private TicketService ticketService;

    private final ObjectMapper objectMapper = new ObjectMapper();

    private OrderPaidConsumer consumer() {
        return new OrderPaidConsumer(objectMapper, orderRepository, ticketService);
    }

    private Order orderOf(UUID id, int quantity, String holderNamesJson) {
        Order order = new Order();
        ReflectionTestUtils.setField(order, "id", id);
        ReflectionTestUtils.setField(order, "eventId", UUID.randomUUID());
        ReflectionTestUtils.setField(order, "ticketTypeId", UUID.randomUUID());
        ReflectionTestUtils.setField(order, "batchId", UUID.randomUUID());
        ReflectionTestUtils.setField(order, "buyerUserId", UUID.randomUUID());
        ReflectionTestUtils.setField(order, "quantity", quantity);
        ReflectionTestUtils.setField(order, "buyerCpfCnpj", "11144477735");
        ReflectionTestUtils.setField(order, "holderNamesJson", holderNamesJson);
        return order;
    }

    @Test
    void pedidoComHolderNamesValido_repassaListaParaOTicketService() {
        UUID orderId = UUID.randomUUID();
        Order order = orderOf(orderId, 2, "[\"Ana Silva\",\"Bruno Costa\"]");
        when(orderRepository.findById(orderId)).thenReturn(Optional.of(order));

        consumer().onOrderPaid("{\"orderId\": \"" + orderId + "\"}");

        verify(ticketService).generateForOrder(eq(orderId), eq(order.getEventId()), eq(order.getTicketTypeId()),
                eq(order.getBatchId()), eq(order.getBuyerUserId()), eq(2), eq("11144477735"),
                eq(List.of("Ana Silva", "Bruno Costa")));
    }

    @Test
    void pedidoSemHolderNames_repassaNulo() {
        UUID orderId = UUID.randomUUID();
        Order order = orderOf(orderId, 1, null);
        when(orderRepository.findById(orderId)).thenReturn(Optional.of(order));

        consumer().onOrderPaid("{\"orderId\": \"" + orderId + "\"}");

        verify(ticketService).generateForOrder(eq(orderId), any(), any(), any(), any(), eq(1), any(), eq(null));
    }

    @Test
    void pedidoComHolderNamesCorrompido_repassaNuloSemQuebrar() {
        UUID orderId = UUID.randomUUID();
        Order order = orderOf(orderId, 1, "isso não é json");
        when(orderRepository.findById(orderId)).thenReturn(Optional.of(order));

        consumer().onOrderPaid("{\"orderId\": \"" + orderId + "\"}");

        verify(ticketService).generateForOrder(eq(orderId), any(), any(), any(), any(), eq(1), any(), eq(null));
    }

    @Test
    void pedidoNaoEncontrado_naoChamaTicketService() {
        UUID orderId = UUID.randomUUID();
        when(orderRepository.findById(orderId)).thenReturn(Optional.empty());

        consumer().onOrderPaid("{\"orderId\": \"" + orderId + "\"}");

        org.mockito.Mockito.verifyNoInteractions(ticketService);
    }
}
