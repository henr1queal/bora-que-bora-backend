package br.com.silva.henrique.workerbookings.payment;

import java.math.BigDecimal;
import java.util.UUID;

public interface PaymentGateway {

    CheckoutSession createCheckout(UUID orderId, BigDecimal amount, String producerWalletId, BuyerData buyer);

    PaymentResult refund(UUID orderId, String paymentReference, BigDecimal amount);
}
