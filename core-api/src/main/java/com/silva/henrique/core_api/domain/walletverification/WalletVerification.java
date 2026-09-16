package com.silva.henrique.core_api.domain.walletverification;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.UuidGenerator;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Pagamento de teste pra confirmar que o walletId vinculado pela produtora recebe de verdade —
 * resolve o achado da auditoria de que linkPaymentAccount grava o walletId sem validar contra a
 * Asaas. worker-bookings quem cria o checkout de verdade e processa o webhook (mesmo padrão de
 * escrita cross-serviço já usado pra "batches"/"coupons") — aqui só criamos o pedido e expomos o
 * status pro frontend (poll), igual ao fluxo normal de compra de ingresso.
 */
@Entity
@Table(name = "wallet_verifications")
@Getter
@Setter
@NoArgsConstructor
public class WalletVerification {

    @Id
    @GeneratedValue
    @UuidGenerator(style = UuidGenerator.Style.VERSION_7)
    private UUID id;

    @Column(nullable = false)
    private UUID companyId;

    /**
     * WalletId vigente no momento em que o teste foi criado — a confirmação do webhook só marca
     * Company.walletVerifiedAt se o walletId atual da empresa ainda for este (evita marcar como
     * verificado um wallet diferente do que de fato recebeu o pagamento, caso a produtora troque o
     * walletId enquanto o teste está pendente).
     */
    @Column(nullable = false)
    private String walletIdSnapshot;

    @Column(nullable = false)
    private BigDecimal amount;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private WalletVerificationStatus status = WalletVerificationStatus.PENDING_CHECKOUT;

    private String asaasCheckoutId;

    private String asaasPaymentId;

    @Column(columnDefinition = "TEXT")
    private String checkoutUrl;

    private String failureReason;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    private Instant paidAt;

    private Instant refundedAt;

    public WalletVerification(UUID companyId, String walletIdSnapshot, BigDecimal amount) {
        this.companyId = companyId;
        this.walletIdSnapshot = walletIdSnapshot;
        this.amount = amount;
    }

    @PrePersist
    void onCreate() {
        createdAt = Instant.now();
    }
}
