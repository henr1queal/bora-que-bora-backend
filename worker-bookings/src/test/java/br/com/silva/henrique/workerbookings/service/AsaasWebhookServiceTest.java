package br.com.silva.henrique.workerbookings.service;

import br.com.silva.henrique.workerbookings.domain.BatchStockRepository;
import br.com.silva.henrique.workerbookings.domain.CompanyWalletRepository;
import br.com.silva.henrique.workerbookings.domain.Order;
import br.com.silva.henrique.workerbookings.domain.OrderRepository;
import br.com.silva.henrique.workerbookings.domain.User;
import br.com.silva.henrique.workerbookings.domain.UserRepository;
import br.com.silva.henrique.workerbookings.domain.WalletVerificationRepository;
import br.com.silva.henrique.workerbookings.domain.WalletVerificationView;
import br.com.silva.henrique.workerbookings.email.EmailService;
import br.com.silva.henrique.workerbookings.payment.PaymentGateway;
import br.com.silva.henrique.workerbookings.records.AsaasWebhookEventDTO;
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

    @Mock
    private UserRepository userRepository;

    @Mock
    private EmailService emailService;

    @Mock
    private OrderPaidProducer orderPaidProducer;

    @Mock
    private OrderFailedProducer orderFailedProducer;

    @Mock
    private WalletVerificationRepository walletVerificationRepository;

    @Mock
    private CompanyWalletRepository companyWalletRepository;

    @InjectMocks
    private AsaasWebhookService webhookService;

    private Order pendingOrder(UUID batchId) {
        return new Order(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), batchId, UUID.randomUUID(),
                2, BigDecimal.TEN, BigDecimal.valueOf(20), BigDecimal.ZERO, BigDecimal.valueOf(20), "PENDING",
                "checkout-123", "https://sandbox.asaas.com/checkout/123", "11144477735", null);
    }

    private User buyerOf(Order order) {
        User buyer = new User();
        ReflectionTestUtils.setField(buyer, "id", order.getBuyerUserId());
        ReflectionTestUtils.setField(buyer, "email", "comprador@teste.com");
        return buyer;
    }

    @Test
    void checkoutPaid_decrementaEstoqueEResolvePaymentReference() {
        UUID batchId = UUID.randomUUID();
        Order order = pendingOrder(batchId);
        when(orderRepository.markPaidIfPending("checkout-123")).thenReturn(1);
        when(orderRepository.findByAsaasCheckoutId("checkout-123")).thenReturn(Optional.of(order));
        when(paymentGateway.resolvePaymentId("checkout-123")).thenReturn("pay_xyz");
        when(userRepository.findById(order.getBuyerUserId())).thenReturn(Optional.of(buyerOf(order)));

        webhookService.process(new AsaasWebhookEventDTO("evt_1", "CHECKOUT_PAID",
                new AsaasWebhookEventDTO.Checkout("checkout-123", "PAID")));

        verify(batchStockRepository).decrementAvailable(eq(batchId), anyInt());
        verify(orderRepository).save(order);
        assertThat(order.getPaymentReference()).isEqualTo("pay_xyz");
        verify(emailService).sendPurchaseConfirmed("comprador@teste.com", 2, order.getTotalAmount());
        verify(orderPaidProducer).publish(order.getId());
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
    void checkoutCanceled_marcaFailedSeAindaPendente_eLiberaEstoque() {
        UUID batchId = UUID.randomUUID();
        Order order = pendingOrder(batchId);
        when(orderRepository.markFailedIfPending("checkout-456")).thenReturn(1);
        when(orderRepository.findByAsaasCheckoutId("checkout-456")).thenReturn(Optional.of(order));

        webhookService.process(new AsaasWebhookEventDTO("evt_4", "CHECKOUT_CANCELED",
                new AsaasWebhookEventDTO.Checkout("checkout-456", "CANCELED")));

        verify(orderRepository).markFailedIfPending("checkout-456");
        verify(orderFailedProducer).publish(order.getId(), batchId, order.getQuantity());
    }

    @Test
    void checkoutCanceled_reentregaDeWebhookJaProcessado_naoLiberaEstoqueDeNovo() {
        when(orderRepository.markFailedIfPending("checkout-456")).thenReturn(0);

        webhookService.process(new AsaasWebhookEventDTO("evt_5", "CHECKOUT_CANCELED",
                new AsaasWebhookEventDTO.Checkout("checkout-456", "CANCELED")));

        verify(orderRepository, never()).findByAsaasCheckoutId(anyString());
        verify(orderFailedProducer, never()).publish(any(), any(), anyInt());
    }

    @Test
    void checkoutPaid_naoEhPedido_masEhTesteDeWalletId_confirmaVerificacao() {
        UUID companyId = UUID.randomUUID();
        UUID verificationId = UUID.randomUUID();
        WalletVerificationView verification = new WalletVerificationView();
        ReflectionTestUtils.setField(verification, "id", verificationId);
        ReflectionTestUtils.setField(verification, "companyId", companyId);
        ReflectionTestUtils.setField(verification, "walletIdSnapshot", "wallet-abc");
        ReflectionTestUtils.setField(verification, "asaasCheckoutId", "checkout-789");

        when(orderRepository.markPaidIfPending("checkout-789")).thenReturn(0);
        when(walletVerificationRepository.markPaidIfAwaiting("checkout-789")).thenReturn(1);
        when(walletVerificationRepository.findByAsaasCheckoutId("checkout-789")).thenReturn(Optional.of(verification));
        when(paymentGateway.resolvePaymentId("checkout-789")).thenReturn("pay_test_1");
        when(companyWalletRepository.markWalletVerifiedIfWalletMatches(companyId, "wallet-abc")).thenReturn(1);

        webhookService.process(new AsaasWebhookEventDTO("evt_6", "CHECKOUT_PAID",
                new AsaasWebhookEventDTO.Checkout("checkout-789", "PAID")));

        verify(walletVerificationRepository).setPaymentReference(verificationId, "pay_test_1");
        verify(companyWalletRepository).markWalletVerifiedIfWalletMatches(companyId, "wallet-abc");
        verify(orderRepository, never()).findByAsaasCheckoutId(anyString());
    }

    @Test
    void checkoutCanceled_naoEhPedido_masEhTesteDeWalletId_marcaFailed() {
        when(orderRepository.markFailedIfPending("checkout-789")).thenReturn(0);
        when(walletVerificationRepository.markFailedIfAwaiting("checkout-789")).thenReturn(1);

        webhookService.process(new AsaasWebhookEventDTO("evt_7", "CHECKOUT_CANCELED",
                new AsaasWebhookEventDTO.Checkout("checkout-789", "CANCELED")));

        verify(walletVerificationRepository).markFailedIfAwaiting("checkout-789");
        verify(orderRepository, never()).findByAsaasCheckoutId(anyString());
    }
}
