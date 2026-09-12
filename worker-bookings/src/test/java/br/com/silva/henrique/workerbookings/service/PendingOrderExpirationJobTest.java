package br.com.silva.henrique.workerbookings.service;

import br.com.silva.henrique.workerbookings.domain.Order;
import br.com.silva.henrique.workerbookings.domain.OrderRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PendingOrderExpirationJobTest {

    @Mock
    private OrderRepository orderRepository;

    @Mock
    private OrderFailedProducer orderFailedProducer;

    private PendingOrderExpirationJob job() {
        return new PendingOrderExpirationJob(orderRepository, orderFailedProducer, 60);
    }

    private Order stuckOrder(UUID id, UUID batchId) {
        Order order = new Order(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), batchId,
                UUID.randomUUID(), 3, BigDecimal.TEN, BigDecimal.valueOf(30), BigDecimal.ZERO,
                BigDecimal.valueOf(30), "PENDING", "checkout-stuck", "https://sandbox.asaas.com/checkout/stuck",
                "11144477735", null);
        ReflectionTestUtils.setField(order, "id", id);
        return order;
    }

    @Test
    void pedidoTravadoAlemDoTimeout_expiraELiberaEstoque() {
        UUID orderId = UUID.randomUUID();
        UUID batchId = UUID.randomUUID();
        Order stuck = stuckOrder(orderId, batchId);
        when(orderRepository.findByStatusAndCreatedAtBefore(eq("PENDING"), any())).thenReturn(List.of(stuck));
        when(orderRepository.markFailedIfPending("checkout-stuck")).thenReturn(1);

        job().expireStuckPendingOrders();

        verify(orderRepository).markFailedIfPending("checkout-stuck");
        verify(orderFailedProducer).publish(orderId, batchId, 3);
    }

    @Test
    void pedidoQueAcabouDeSerConfirmado_naoExpiraNemLiberaEstoqueDeNovo() {
        UUID orderId = UUID.randomUUID();
        Order stuck = stuckOrder(orderId, UUID.randomUUID());
        when(orderRepository.findByStatusAndCreatedAtBefore(eq("PENDING"), any())).thenReturn(List.of(stuck));
        when(orderRepository.markFailedIfPending("checkout-stuck")).thenReturn(0);

        job().expireStuckPendingOrders();

        verify(orderFailedProducer, never()).publish(any(), any(), anyInt());
    }

    @Test
    void semPedidosTravados_naoFazNada() {
        when(orderRepository.findByStatusAndCreatedAtBefore(eq("PENDING"), any())).thenReturn(List.of());

        job().expireStuckPendingOrders();

        verify(orderRepository, never()).markFailedIfPending(any());
        verify(orderFailedProducer, never()).publish(any(), any(), anyInt());
    }
}
