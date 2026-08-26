package com.silva.henrique.core_api.domain.event;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface EventRepository extends JpaRepository<Event, UUID> {

    Page<Event> findByStatus(EventStatus status, Pageable pageable);

    Page<Event> findByCompanyId(UUID companyId, Pageable pageable);

    Page<Event> findByCompanyIdAndStatus(UUID companyId, EventStatus status, Pageable pageable);
}
