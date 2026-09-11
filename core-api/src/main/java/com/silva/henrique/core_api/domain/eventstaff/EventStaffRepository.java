package com.silva.henrique.core_api.domain.eventstaff;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface EventStaffRepository extends JpaRepository<EventStaff, UUID> {

    List<EventStaff> findByEventIdOrderByCreatedAtAsc(UUID eventId);

    List<EventStaff> findByCompanyMemberId(UUID companyMemberId);

    boolean existsByEventIdAndCompanyMemberId(UUID eventId, UUID companyMemberId);
}
