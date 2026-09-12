package br.com.silva.henrique.workerbookings.payment;

import java.math.BigDecimal;
import java.util.UUID;

public interface PaymentGateway {

    CheckoutSession createCheckout(UUID orderId, BigDecimal totalAmount, BigDecimal producerAmount,
                                    String producerWalletId, BuyerData buyer, String description);

    PaymentResult refund(UUID orderId, String paymentReference, BigDecimal amount);

    /** Resolve o id do Payment real a partir do id do Checkout Session — necessário pro refund funcionar. */
    String resolvePaymentId(String checkoutId);
}
