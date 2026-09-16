package br.com.silva.henrique.workerbookings.service;

import br.com.silva.henrique.workerbookings.domain.Order;
import br.com.silva.henrique.workerbookings.domain.OrderRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class EventCancellationConsumerTest {

    @Mock
    private OrderRepository orderRepository;

    @Mock
    private RefundService refundService;

    @Mock
    private OrderFailedProducer orderFailedProducer;

    @Mock
    private EventCancellationNotificationService notificationService;

    private EventCancellationConsumer consumer;

    @BeforeEach
    void setUp() {
        consumer = new EventCancellationConsumer(new ObjectMapper(), orderRepository, refundService,
                orderFailedProducer, notificationService);
    }

    private Order orderWithStatus(UUID id, UUID batchId, String status) {
        Order order = new Order(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), batchId,
                UUID.randomUUID(), 2, BigDecimal.TEN, BigDecimal.valueOf(20), BigDecimal.ZERO,
                BigDecimal.valueOf(20), status, "checkout-1", "https://sandbox.asaas.com/checkout/1", "11144477735", null);
        ReflectionTestUtils.setField(order, "id", id);
        return order;
    }

    @Test
    void pedidoPending_cancelaSemChamarAsaasEEliberaEstoque() {
        UUID eventId = UUID.randomUUID();
        UUID orderId = UUID.randomUUID();
        UUID batchId = UUID.randomUUID();
        Order pending = orderWithStatus(orderId, batchId, "PENDING");
        when(orderRepository.findByEventIdAndStatusIn(any(), anyList())).thenReturn(List.of(pending));
        when(orderRepository.markCancelledIfPending(orderId)).thenReturn(1);

        consumer.onEventCancelled("{\"eventId\": \"" + eventId + "\"}");

        verify(orderRepository).markCancelledIfPending(orderId);
        verify(orderFailedProducer).publish(orderId, batchId, 2);
        verify(refundService, never()).refundForEventCancellation(any());
        verify(notificationService).notifyAffected(eventId, List.of(pending));
    }

    @Test
    void pedidoPaid_vaiParaOFluxoDeEstorno() {
        UUID eventId = UUID.randomUUID();
        UUID orderId = UUID.randomUUID();
        Order paid = orderWithStatus(orderId, UUID.randomUUID(), "PAID");
        when(orderRepository.findByEventIdAndStatusIn(any(), anyList())).thenReturn(List.of(paid));

        consumer.onEventCancelled("{\"eventId\": \"" + eventId + "\"}");

        verify(refundService).refundForEventCancellation(paid);
        verify(orderRepository, never()).markCancelledIfPending(any());
        verify(orderFailedProducer, never()).publish(any(), any(), org.mockito.ArgumentMatchers.anyInt());
        verify(notificationService).notifyAffected(eventId, List.of(paid));
    }

    @Test
    void pedidoPendingQueVirouPaidNoMeioTempo_naoCancelaNemLiberaEstoque() {
        UUID eventId = UUID.randomUUID();
        UUID orderId = UUID.randomUUID();
        Order pending = orderWithStatus(orderId, UUID.randomUUID(), "PENDING");
        when(orderRepository.findByEventIdAndStatusIn(any(), anyList())).thenReturn(List.of(pending));
        when(orderRepository.markCancelledIfPending(orderId)).thenReturn(0);

        consumer.onEventCancelled("{\"eventId\": \"" + eventId + "\"}");

        verify(orderFailedProducer, never()).publish(any(), any(), org.mockito.ArgumentMatchers.anyInt());
        verify(refundService, never()).refundForEventCancellation(any());
        verify(notificationService).notifyAffected(eventId, List.of());
    }
}
