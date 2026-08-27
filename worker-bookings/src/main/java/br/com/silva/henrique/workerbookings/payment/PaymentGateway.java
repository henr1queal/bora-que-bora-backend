package br.com.silva.henrique.workerbookings.payment;

import java.math.BigDecimal;
import java.util.UUID;

/** Sem acoplamento a provedor real ainda — decisão consciente de deixar um adapter mock por enquanto. */
public interface PaymentGateway {

    PaymentResult charge(UUID orderId, BigDecimal amount, String paymentToken);

    PaymentResult refund(UUID orderId, String paymentReference, BigDecimal amount);
}
