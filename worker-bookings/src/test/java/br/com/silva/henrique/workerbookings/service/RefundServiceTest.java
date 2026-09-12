package br.com.silva.henrique.workerbookings.service;

import br.com.silva.henrique.workerbookings.domain.Order;
import br.com.silva.henrique.workerbookings.domain.OrderRepository;
import br.com.silva.henrique.workerbookings.domain.User;
import br.com.silva.henrique.workerbookings.domain.UserRepository;
import br.com.silva.henrique.workerbookings.email.EmailService;
import br.com.silva.henrique.workerbookings.payment.PaymentGateway;
import br.com.silva.henrique.workerbookings.payment.PaymentResult;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RefundServiceTest {

    @Mock
    private OrderRepository orderRepository;

    @Mock
    private PaymentGateway paymentGateway;

    @Mock
    private UserRepository userRepository;

    @Mock
    private EmailService emailService;

    @InjectMocks
    private RefundService refundService;

    private Order paidOrder(String paymentReference) {
        Order order = new Order(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                UUID.randomUUID(), 1, BigDecimal.TEN, BigDecimal.TEN, BigDecimal.ZERO, BigDecimal.TEN, "PAID",
                "checkout-123", "https://sandbox.asaas.com/checkout/123", "11144477735", null);
        order.setPaymentReference(paymentReference);
        return order;
    }

    private User buyerOf(Order order) {
        User buyer = new User();
        ReflectionTestUtils.setField(buyer, "id", order.getBuyerUserId());
        ReflectionTestUtils.setField(buyer, "email", "comprador@teste.com");
        return buyer;
    }

    @Test
    void refundOne_usaPaymentReferenceJaResolvido_semChamarResolvePaymentId() {
        Order order = paidOrder("pay_abc123");
        when(paymentGateway.refund(order.getId(), "pay_abc123", order.getTotalAmount()))
                .thenReturn(new PaymentResult(true, "pay_abc123", "ok"));
        when(userRepository.findById(order.getBuyerUserId())).thenReturn(Optional.of(buyerOf(order)));

        refundService.refundOne(order);

        assertThat(order.getStatus()).isEqualTo("REFUNDED");
        verify(paymentGateway, never()).resolvePaymentId(anyString());
        verify(orderRepository).save(order);
        verify(emailService).sendRefundCompleted("comprador@teste.com", order.getTotalAmount());
    }

    @Test
    void refundOne_paymentReferenceNulo_resolveAntesDeEstornar() {
        Order order = paidOrder(null);
        when(paymentGateway.resolvePaymentId("checkout-123")).thenReturn("pay_resolved");
        when(paymentGateway.refund(order.getId(), "pay_resolved", order.getTotalAmount()))
                .thenReturn(new PaymentResult(true, "pay_resolved", "ok"));

        refundService.refundOne(order);

        assertThat(order.getPaymentReference()).isEqualTo("pay_resolved");
        assertThat(order.getStatus()).isEqualTo("REFUNDED");
        verify(paymentGateway).resolvePaymentId("checkout-123");
        verify(orderRepository).save(order);
    }

    @Test
    void refundOne_gatewayRetornaFalha_marcaRefundFailed() {
        Order order = paidOrder("pay_abc123");
        when(paymentGateway.refund(any(), anyString(), any()))
                .thenReturn(new PaymentResult(false, "pay_abc123", "erro qualquer"));
        when(userRepository.findById(order.getBuyerUserId())).thenReturn(Optional.of(buyerOf(order)));

        refundService.refundOne(order);

        assertThat(order.getStatus()).isEqualTo("REFUND_FAILED");
        verify(orderRepository).save(order);
        verify(emailService).sendRefundFailed("comprador@teste.com");
    }

    @Test
    void refundOne_gatewayLancaExcecao_marcaRefundFailedSemPropagar() {
        Order order = paidOrder("pay_abc123");
        when(paymentGateway.refund(any(), anyString(), any())).thenThrow(new RuntimeException("timeout"));

        refundService.refundOne(order);

        assertThat(order.getStatus()).isEqualTo("REFUND_FAILED");
        verify(orderRepository).save(order);
    }
}
