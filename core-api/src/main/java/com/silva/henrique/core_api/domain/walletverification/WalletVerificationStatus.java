package com.silva.henrique.core_api.domain.walletverification;

public enum WalletVerificationStatus {
    /** Só criado, worker-bookings ainda não montou o checkout na Asaas. */
    PENDING_CHECKOUT,
    /** Checkout criado — aguardando a produtora pagar. */
    AWAITING_PAYMENT,
    PAID,
    REFUNDED,
    FAILED
}
