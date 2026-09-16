package com.silva.henrique.core_api.domain.ticket;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TicketRepository extends JpaRepository<Ticket, UUID> {

    List<Ticket> findByOrderIdOrderBySequenceInOrder(UUID orderId);

    List<Ticket> findByEventIdOrderByCreatedAtAsc(UUID eventId);

    /** Ingressos recebidos por transferência de outra conta (holderUserId setado só depois de aceita). */
    List<Ticket> findByHolderUserIdOrderByCreatedAtDesc(UUID holderUserId);

    Optional<Ticket> findByCode(String code);

    boolean existsByOrderId(UUID orderId);

    boolean existsByOrderIdAndStatus(UUID orderId, TicketStatus status);

    boolean existsByEventIdAndStatus(UUID eventId, TicketStatus status);

    /** Update condicional — só valida se ainda estiver VALID. Retorno 0 = já usado, cancelado ou inexistente. */
    @Modifying
    @Query("update Ticket t set t.status = 'USED', t.usedAt = CURRENT_TIMESTAMP, t.usedByUserId = :usedByUserId " +
            "where t.code = :code and t.status = 'VALID'")
    int markUsedIfValid(@Param("code") String code, @Param("usedByUserId") UUID usedByUserId);

    @Modifying
    @Query("update Ticket t set t.status = 'CANCELLED' where t.orderId = :orderId and t.status = 'VALID'")
    void cancelAllByOrderId(@Param("orderId") UUID orderId);

    @Modifying
    @Query("update Ticket t set t.status = 'CANCELLED' where t.eventId = :eventId and t.status = 'VALID'")
    void cancelAllByEventId(@Param("eventId") UUID eventId);
}
