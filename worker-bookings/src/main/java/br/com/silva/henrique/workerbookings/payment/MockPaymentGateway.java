package br.com.silva.henrique.workerbookings.payment;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.UUID;

@Component
@ConditionalOnProperty(name = "payment.gateway", havingValue = "mock", matchIfMissing = true)
public class MockPaymentGateway implements PaymentGateway {

    @Override
    public CheckoutSession createCheckout(UUID orderId, BigDecimal totalAmount, BigDecimal producerAmount,
                                           String producerWalletId, BuyerData buyer, String description) {
        String checkoutId = "mock-checkout-" + UUID.randomUUID();
        return new CheckoutSession(checkoutId, "https://mock.invalid/checkout/" + checkoutId);
    }

    @Override
    public PaymentResult refund(UUID orderId, String paymentReference, BigDecimal amount) {
        return new PaymentResult(true, "mock-refund-" + UUID.randomUUID(), "ok");
    }

    @Override
    public String resolvePaymentId(String checkoutId) {
        return "mock-payment-" + checkoutId;
    }
}
