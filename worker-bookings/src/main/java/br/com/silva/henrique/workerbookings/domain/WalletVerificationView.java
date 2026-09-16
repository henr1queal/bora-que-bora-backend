package br.com.silva.henrique.workerbookings.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Não-owning — a tabela "wallet_verifications" pertence ao core-api. Aqui criamos o checkout de
 * teste de verdade na Asaas e processamos o webhook (mesmo padrão de escrita cross-serviço já usado
 * pra "coupons"/"orders") — as transições de status usam @Modifying condicionais em
 * WalletVerificationRepository, nunca save() direto sobre esta entidade.
 */
@Entity
@Table(name = "wallet_verifications")
@Getter
@NoArgsConstructor
public class WalletVerificationView {

    @Id
    private UUID id;

    @Column(name = "company_id")
    private UUID companyId;

    @Column(name = "wallet_id_snapshot")
    private String walletIdSnapshot;

    private BigDecimal amount;

    private String status;

    @Column(name = "asaas_checkout_id")
    private String asaasCheckoutId;

    @Column(name = "asaas_payment_id")
    private String asaasPaymentId;

    @Column(name = "checkout_url")
    private String checkoutUrl;

    @Column(name = "failure_reason")
    private String failureReason;

    @Column(name = "created_at")
    private Instant createdAt;

    @Column(name = "paid_at")
    private Instant paidAt;

    @Column(name = "refunded_at")
    private Instant refundedAt;
}
