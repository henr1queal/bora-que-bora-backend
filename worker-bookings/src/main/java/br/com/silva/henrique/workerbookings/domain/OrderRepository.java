package br.com.silva.henrique.workerbookings.domain;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface OrderRepository extends JpaRepository<Order, UUID> {

    Optional<Order> findBySourceReservationId(UUID sourceReservationId);

    Optional<Order> findByAsaasCheckoutId(String asaasCheckoutId);

    List<Order> findByEventIdAndStatusIn(UUID eventId, List<String> statuses);

    /** Rede de segurança — pedidos travados em PENDING além do timeout, caso o webhook de expiração da Asaas nunca chegue. */
    List<Order> findByStatusAndCreatedAtBefore(String status, Instant cutoff);

    /**
     * Update condicional — só afeta o pedido se ainda estiver PENDING. Retorno 0 = reentrega de webhook já processada.
     * @Transactional aqui mesmo (não só no chamador): consultas @Modifying exigem uma transação ativa pra
     * executar, e nem todo chamador (ex: job @Scheduled) necessariamente já está dentro de uma.
     */
    @Transactional
    @Modifying
    @Query("update Order o set o.status = 'PAID', o.updatedAt = CURRENT_TIMESTAMP " +
            "where o.asaasCheckoutId = :checkoutId and o.status = 'PENDING'")
    int markPaidIfPending(@Param("checkoutId") String checkoutId);

    @Transactional
    @Modifying
    @Query("update Order o set o.status = 'FAILED', o.updatedAt = CURRENT_TIMESTAMP " +
            "where o.asaasCheckoutId = :checkoutId and o.status = 'PENDING'")
    int markFailedIfPending(@Param("checkoutId") String checkoutId);

    /**
     * Cancelamento de pedido que nunca foi cobrado (ex: evento cancelado com pedido ainda PENDING) —
     * diferente de markFailedIfPending: não representa uma tentativa de pagamento que falhou, é um
     * pedido que nunca chegou a ser pago e não faz sentido tentar estornar na Asaas.
     */
    @Transactional
    @Modifying
    @Query("update Order o set o.status = 'CANCELLED', o.updatedAt = CURRENT_TIMESTAMP " +
            "where o.id = :orderId and o.status = 'PENDING'")
    int markCancelledIfPending(@Param("orderId") UUID orderId);
}
