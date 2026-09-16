package com.silva.henrique.core_api.domain.referrer;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface ReferrerRepository extends JpaRepository<Referrer, UUID> {

    List<Referrer> findByEventIdOrderByCreatedAtDesc(UUID eventId);
}
