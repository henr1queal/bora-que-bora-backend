package br.com.silva.henrique.workerbookings.domain;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface OrderRepository extends JpaRepository<Order, UUID> {

    Optional<Order> findBySourceReservationId(UUID sourceReservationId);

    Optional<Order> findByAsaasCheckoutId(String asaasCheckoutId);

    List<Order> findByEventIdAndStatusIn(UUID eventId, List<String> statuses);

    /** Update condicional — só afeta o pedido se ainda estiver PENDING. Retorno 0 = reentrega de webhook já processada. */
    @Modifying
    @Query("update Order o set o.status = 'PAID', o.updatedAt = CURRENT_TIMESTAMP " +
            "where o.asaasCheckoutId = :checkoutId and o.status = 'PENDING'")
    int markPaidIfPending(@Param("checkoutId") String checkoutId);

    @Modifying
    @Query("update Order o set o.status = 'FAILED', o.updatedAt = CURRENT_TIMESTAMP " +
            "where o.asaasCheckoutId = :checkoutId and o.status = 'PENDING'")
    int markFailedIfPending(@Param("checkoutId") String checkoutId);
}
