package br.com.silva.henrique.workerbookings.payment;

public record PaymentResult(boolean success, String reference, String message) {
}
