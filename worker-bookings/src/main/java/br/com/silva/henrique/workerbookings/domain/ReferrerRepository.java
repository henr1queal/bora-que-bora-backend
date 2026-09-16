package br.com.silva.henrique.workerbookings.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface ReferrerRepository extends JpaRepository<ReferrerView, UUID> {

    Optional<ReferrerView> findByEventIdAndCodeIgnoreCaseAndActiveTrue(UUID eventId, String code);
}
