package br.com.silva.henrique.workerbookings.service;

import br.com.silva.henrique.workerbookings.domain.BatchStockRepository;
import br.com.silva.henrique.workerbookings.domain.Order;
import br.com.silva.henrique.workerbookings.domain.OrderRepository;
import br.com.silva.henrique.workerbookings.payment.PaymentGateway;
import br.com.silva.henrique.workerbookings.records.AsaasWebhookEventDTO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AsaasWebhookServiceTest {

    @Mock
    private OrderRepository orderRepository;

    @Mock
    private BatchStockRepository batchStockRepository;

    @Mock
    private PaymentGateway paymentGateway;

    @InjectMocks
    private AsaasWebhookService webhookService;

    private Order pendingOrder(UUID batchId) {
        return new Order(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), batchId, UUID.randomUUID(),
                2, BigDecimal.TEN, BigDecimal.valueOf(20), BigDecimal.ZERO, BigDecimal.valueOf(20), "PENDING",
                "checkout-123", "https://sandbox.asaas.com/checkout/123");
    }

    @Test
    void checkoutPaid_decrementaEstoqueEResolvePaymentReference() {
        UUID batchId = UUID.randomUUID();
        Order order = pendingOrder(batchId);
        when(orderRepository.markPaidIfPending("checkout-123")).thenReturn(1);
        when(orderRepository.findByAsaasCheckoutId("checkout-123")).thenReturn(Optional.of(order));
        when(paymentGateway.resolvePaymentId("checkout-123")).thenReturn("pay_xyz");

        webhookService.process(new AsaasWebhookEventDTO("evt_1", "CHECKOUT_PAID",
                new AsaasWebhookEventDTO.Checkout("checkout-123", "PAID")));

        verify(batchStockRepository).decrementAvailable(eq(batchId), anyInt());
        verify(orderRepository).save(order);
        assertThat(order.getPaymentReference()).isEqualTo("pay_xyz");
    }

    @Test
    void checkoutPaid_reentregaDeWebhookJaProcessado_naoFazNadaDeNovo() {
        when(orderRepository.markPaidIfPending("checkout-123")).thenReturn(0);

        webhookService.process(new AsaasWebhookEventDTO("evt_2", "CHECKOUT_PAID",
                new AsaasWebhookEventDTO.Checkout("checkout-123", "PAID")));

        verify(orderRepository, never()).findByAsaasCheckoutId(anyString());
        verify(batchStockRepository, never()).decrementAvailable(any(), anyInt());
        verify(paymentGateway, never()).resolvePaymentId(anyString());
    }

    @Test
    void checkoutPaid_falhaAoResolverPaymentId_naoQuebraOProcessamento() {
        UUID batchId = UUID.randomUUID();
        Order order = pendingOrder(batchId);
        when(orderRepository.markPaidIfPending("checkout-123")).thenReturn(1);
        when(orderRepository.findByAsaasCheckoutId("checkout-123")).thenReturn(Optional.of(order));
        when(paymentGateway.resolvePaymentId("checkout-123")).thenThrow(new RuntimeException("Asaas fora do ar"));

        webhookService.process(new AsaasWebhookEventDTO("evt_3", "CHECKOUT_PAID",
                new AsaasWebhookEventDTO.Checkout("checkout-123", "PAID")));

        verify(batchStockRepository).decrementAvailable(eq(batchId), anyInt());
        assertThat(order.getPaymentReference()).isNull();
    }

    @Test
    void checkoutCanceled_marcaFailedSeAindaPendente() {
        when(orderRepository.markFailedIfPending("checkout-456")).thenReturn(1);

        webhookService.process(new AsaasWebhookEventDTO("evt_4", "CHECKOUT_CANCELED",
                new AsaasWebhookEventDTO.Checkout("checkout-456", "CANCELED")));

        verify(orderRepository).markFailedIfPending("checkout-456");
    }
}
