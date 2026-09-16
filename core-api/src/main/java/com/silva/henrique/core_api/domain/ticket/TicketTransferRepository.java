package com.silva.henrique.core_api.domain.ticket;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface TicketTransferRepository extends JpaRepository<TicketTransfer, UUID> {

    Optional<TicketTransfer> findByToken(UUID token);

    boolean existsByOriginalTicketIdAndStatus(UUID originalTicketId, TicketTransferStatus status);
}
