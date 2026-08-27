package br.com.silva.henrique.workerbookings.payment;

import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.UUID;

@Component
public class MockPaymentGateway implements PaymentGateway {

    @Override
    public PaymentResult charge(UUID orderId, BigDecimal amount, String paymentToken) {
        return new PaymentResult(true, "mock-charge-" + UUID.randomUUID(), "ok");
    }

    @Override
    public PaymentResult refund(UUID orderId, String paymentReference, BigDecimal amount) {
        return new PaymentResult(true, "mock-refund-" + UUID.randomUUID(), "ok");
    }
}
