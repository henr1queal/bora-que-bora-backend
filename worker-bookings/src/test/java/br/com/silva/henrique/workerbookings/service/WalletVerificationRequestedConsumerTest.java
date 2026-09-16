package br.com.silva.henrique.workerbookings.service;

import br.com.silva.henrique.workerbookings.domain.WalletVerificationRepository;
import br.com.silva.henrique.workerbookings.domain.WalletVerificationView;
import br.com.silva.henrique.workerbookings.payment.CheckoutSession;
import br.com.silva.henrique.workerbookings.payment.PaymentGateway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class WalletVerificationRequestedConsumerTest {

    @Mock
    private WalletVerificationRepository walletVerificationRepository;

    @Mock
    private PaymentGateway paymentGateway;

    private final ObjectMapper objectMapper = new ObjectMapper();

    private WalletVerificationRequestedConsumer consumer() {
        return new WalletVerificationRequestedConsumer(objectMapper, walletVerificationRepository, paymentGateway,
                new BigDecimal("1.99"), new BigDecimal("1.00"));
    }

    private WalletVerificationView pending(UUID id) {
        WalletVerificationView verification = new WalletVerificationView();
        ReflectionTestUtils.setField(verification, "id", id);
        ReflectionTestUtils.setField(verification, "companyId", UUID.randomUUID());
        ReflectionTestUtils.setField(verification, "walletIdSnapshot", "wallet-abc");
        ReflectionTestUtils.setField(verification, "amount", new BigDecimal("10.00"));
        ReflectionTestUtils.setField(verification, "status", "PENDING_CHECKOUT");
        return verification;
    }

    @Test
    void pendente_criaCheckoutComSplitDentroDoValorLiquidoDisponivel() {
        UUID id = UUID.randomUUID();
        WalletVerificationView verification = pending(id);
        when(walletVerificationRepository.findById(id)).thenReturn(Optional.of(verification));
        // amount(10.00) - asaasFixedFee(1.99) - minPlatformMargin(1.00) = 7.01 — precisa ficar
        // estritamente abaixo do valor líquido que a Asaas de fato disponibiliza pro split (8.01).
        when(paymentGateway.createCheckout(eq(id), eq(new BigDecimal("10.00")), eq(new BigDecimal("7.01")),
                eq("wallet-abc"), isNull(), anyString()))
                .thenReturn(new CheckoutSession("checkout-1", "https://sandbox.asaas.com/checkout/1"));

        consumer().onWalletVerificationRequested("{\"walletVerificationId\":\"" + id + "\"}");

        verify(walletVerificationRepository).markCheckoutCreated(id, "checkout-1",
                "https://sandbox.asaas.com/checkout/1");
    }

    @Test
    void jaProcessada_naoCriaCheckoutDeNovo() {
        UUID id = UUID.randomUUID();
        WalletVerificationView verification = pending(id);
        ReflectionTestUtils.setField(verification, "status", "AWAITING_PAYMENT");
        when(walletVerificationRepository.findById(id)).thenReturn(Optional.of(verification));

        consumer().onWalletVerificationRequested("{\"walletVerificationId\":\"" + id + "\"}");

        verify(paymentGateway, never()).createCheckout(any(), any(), any(), any(), any(), any());
    }

    @Test
    void naoEncontrada_ignoraSemQuebrar() {
        UUID id = UUID.randomUUID();
        when(walletVerificationRepository.findById(id)).thenReturn(Optional.empty());

        consumer().onWalletVerificationRequested("{\"walletVerificationId\":\"" + id + "\"}");

        verify(paymentGateway, never()).createCheckout(any(), any(), any(), any(), any(), any());
    }

    @Test
    void falhaAoCriarCheckoutNaAsaas_marcaFailed() {
        UUID id = UUID.randomUUID();
        WalletVerificationView verification = pending(id);
        when(walletVerificationRepository.findById(id)).thenReturn(Optional.of(verification));
        when(paymentGateway.createCheckout(any(), any(), any(), any(), any(), any()))
                .thenThrow(new RuntimeException("Asaas fora do ar"));

        consumer().onWalletVerificationRequested("{\"walletVerificationId\":\"" + id + "\"}");

        verify(walletVerificationRepository).markFailed(id, "Asaas fora do ar");
        verify(walletVerificationRepository, never()).markCheckoutCreated(any(), any(), any());
    }

    @Test
    void falhaComMensagemMuitoLonga_truncaAntesDeSalvar() {
        UUID id = UUID.randomUUID();
        WalletVerificationView verification = pending(id);
        when(walletVerificationRepository.findById(id)).thenReturn(Optional.of(verification));
        String longMessage = "x".repeat(400);
        when(paymentGateway.createCheckout(any(), any(), any(), any(), any(), any()))
                .thenThrow(new RuntimeException(longMessage));

        consumer().onWalletVerificationRequested("{\"walletVerificationId\":\"" + id + "\"}");

        verify(walletVerificationRepository).markFailed(eq(id), argThat(reason -> reason.length() == 255));
    }
}
