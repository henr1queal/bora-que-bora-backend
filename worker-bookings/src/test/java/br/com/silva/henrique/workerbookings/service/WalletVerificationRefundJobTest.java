package br.com.silva.henrique.workerbookings.service;

import br.com.silva.henrique.workerbookings.domain.WalletVerificationRepository;
import br.com.silva.henrique.workerbookings.domain.WalletVerificationView;
import br.com.silva.henrique.workerbookings.payment.PaymentGateway;
import br.com.silva.henrique.workerbookings.payment.PaymentResult;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class WalletVerificationRefundJobTest {

    @Mock
    private WalletVerificationRepository walletVerificationRepository;

    @Mock
    private PaymentGateway paymentGateway;

    private WalletVerificationRefundJob job() {
        return new WalletVerificationRefundJob(walletVerificationRepository, paymentGateway, 5);
    }

    private WalletVerificationView paid(UUID id, String paymentId) {
        WalletVerificationView verification = new WalletVerificationView();
        ReflectionTestUtils.setField(verification, "id", id);
        ReflectionTestUtils.setField(verification, "amount", new BigDecimal("10.00"));
        ReflectionTestUtils.setField(verification, "status", "PAID");
        ReflectionTestUtils.setField(verification, "asaasCheckoutId", "checkout-1");
        ReflectionTestUtils.setField(verification, "asaasPaymentId", paymentId);
        return verification;
    }

    @Test
    void testeConfirmadoHaTempoSuficiente_estornaComSucesso() {
        UUID id = UUID.randomUUID();
        WalletVerificationView verification = paid(id, "pay_1");
        when(walletVerificationRepository.findByStatusAndPaidAtBefore(eq("PAID"), any()))
                .thenReturn(List.of(verification));
        when(paymentGateway.refund(id, "pay_1", new BigDecimal("10.00")))
                .thenReturn(new PaymentResult(true, "pay_1", "ok"));
        when(walletVerificationRepository.markRefunded(id)).thenReturn(1);

        job().refundConfirmedTestPayments();

        verify(walletVerificationRepository).markRefunded(id);
    }

    @Test
    void semPaymentIdAindaResolvido_resolvePrimeiroEDepoisEstorna() {
        UUID id = UUID.randomUUID();
        WalletVerificationView verification = paid(id, null);
        when(walletVerificationRepository.findByStatusAndPaidAtBefore(eq("PAID"), any()))
                .thenReturn(List.of(verification));
        when(paymentGateway.resolvePaymentId("checkout-1")).thenReturn("pay_resolved");
        when(paymentGateway.refund(id, "pay_resolved", new BigDecimal("10.00")))
                .thenReturn(new PaymentResult(true, "pay_resolved", "ok"));
        when(walletVerificationRepository.markRefunded(id)).thenReturn(1);

        job().refundConfirmedTestPayments();

        verify(walletVerificationRepository).setPaymentReference(id, "pay_resolved");
        verify(walletVerificationRepository).markRefunded(id);
    }

    @Test
    void falhaAoResolverPaymentId_naoTentaEstornarAgora() {
        UUID id = UUID.randomUUID();
        WalletVerificationView verification = paid(id, null);
        when(walletVerificationRepository.findByStatusAndPaidAtBefore(eq("PAID"), any()))
                .thenReturn(List.of(verification));
        when(paymentGateway.resolvePaymentId("checkout-1")).thenThrow(new RuntimeException("Asaas fora do ar"));

        job().refundConfirmedTestPayments();

        verify(paymentGateway, never()).refund(any(), any(), any());
        verify(walletVerificationRepository, never()).markRefunded(any());
    }

    @Test
    void falhaAoEstornarNaAsaas_naoMarcaComoRefunded() {
        UUID id = UUID.randomUUID();
        WalletVerificationView verification = paid(id, "pay_1");
        when(walletVerificationRepository.findByStatusAndPaidAtBefore(eq("PAID"), any()))
                .thenReturn(List.of(verification));
        when(paymentGateway.refund(id, "pay_1", new BigDecimal("10.00")))
                .thenReturn(new PaymentResult(false, "pay_1", "erro qualquer"));

        job().refundConfirmedTestPayments();

        verify(walletVerificationRepository, never()).markRefunded(any());
    }

    @Test
    void semTestesConfirmadosPendentesDeEstorno_naoFazNada() {
        when(walletVerificationRepository.findByStatusAndPaidAtBefore(eq("PAID"), any())).thenReturn(List.of());

        job().refundConfirmedTestPayments();

        verify(paymentGateway, never()).refund(any(), any(), any());
    }
}
