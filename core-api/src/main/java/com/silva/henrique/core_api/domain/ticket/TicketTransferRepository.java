package com.silva.henrique.core_api.domain.ticket;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface TicketTransferRepository extends JpaRepository<TicketTransfer, UUID> {

    Optional<TicketTransfer> findByToken(UUID token);

    boolean existsByOriginalTicketIdAndStatus(UUID originalTicketId, TicketTransferStatus status);

    /**
     * Update condicional — mesmo princípio de TicketRepository.markUsedIfValid: um aceite
     * concorrente (duplo clique/duplo Enter) nunca passa duas vezes, porque só uma das duas
     * chamadas encontra o registro ainda PENDING pra atualizar.
     */
    @Modifying
    @Query("update TicketTransfer t set t.status = 'ACCEPTED', t.acceptedAt = CURRENT_TIMESTAMP " +
            "where t.token = :token and t.status = 'PENDING'")
    int markAcceptedIfPending(@Param("token") UUID token);
}
