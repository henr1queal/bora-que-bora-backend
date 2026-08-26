package com.silva.henrique.core_api.domain.tickettype;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface TicketTypeRepository extends JpaRepository<TicketType, UUID> {

    List<TicketType> findByEventIdOrderByDisplayOrderAsc(UUID eventId);
}
