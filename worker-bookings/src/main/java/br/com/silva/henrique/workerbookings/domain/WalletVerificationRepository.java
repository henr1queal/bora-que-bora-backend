package br.com.silva.henrique.workerbookings.domain;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface WalletVerificationRepository extends JpaRepository<WalletVerificationView, UUID> {

    Optional<WalletVerificationView> findByAsaasCheckoutId(String asaasCheckoutId);

    List<WalletVerificationView> findByStatusAndPaidAtBefore(String status, Instant threshold);

    @Modifying
    @Query("update WalletVerificationView w set w.status = 'AWAITING_PAYMENT', w.asaasCheckoutId = :checkoutId, " +
            "w.checkoutUrl = :checkoutUrl where w.id = :id and w.status = 'PENDING_CHECKOUT'")
    int markCheckoutCreated(@Param("id") UUID id, @Param("checkoutId") String checkoutId,
                             @Param("checkoutUrl") String checkoutUrl);

    @Modifying
    @Query("update WalletVerificationView w set w.status = 'FAILED', w.failureReason = :reason " +
            "where w.id = :id and w.status = 'PENDING_CHECKOUT'")
    int markFailed(@Param("id") UUID id, @Param("reason") String reason);

    /** Update condicional — mesmo princípio de OrderRepository.markPaidIfPending, cobre reentrega do webhook. */
    @Modifying
    @Query("update WalletVerificationView w set w.status = 'PAID', w.paidAt = CURRENT_TIMESTAMP " +
            "where w.asaasCheckoutId = :checkoutId and w.status = 'AWAITING_PAYMENT'")
    int markPaidIfAwaiting(@Param("checkoutId") String checkoutId);

    @Modifying
    @Query("update WalletVerificationView w set w.status = 'FAILED', w.failureReason = 'Checkout cancelado ou expirado na Asaas.' " +
            "where w.asaasCheckoutId = :checkoutId and w.status = 'AWAITING_PAYMENT'")
    int markFailedIfAwaiting(@Param("checkoutId") String checkoutId);

    @Modifying
    @Query("update WalletVerificationView w set w.asaasPaymentId = :paymentId where w.id = :id")
    void setPaymentReference(@Param("id") UUID id, @Param("paymentId") String paymentId);

    @Modifying
    @Query("update WalletVerificationView w set w.status = 'REFUNDED', w.refundedAt = CURRENT_TIMESTAMP " +
            "where w.id = :id and w.status = 'PAID'")
    int markRefunded(@Param("id") UUID id);
}
