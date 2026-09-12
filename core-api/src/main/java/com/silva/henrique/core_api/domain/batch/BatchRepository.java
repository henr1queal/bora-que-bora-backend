package com.silva.henrique.core_api.domain.batch;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface BatchRepository extends JpaRepository<Batch, UUID> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select b from Batch b where b.id = :id")
    Optional<Batch> findByIdForUpdate(UUID id);

    Optional<Batch> findFirstByTicketTypeIdAndStatusOrderBySequenceAsc(UUID ticketTypeId, BatchStatus status);

    List<Batch> findByStatusAndEndsAtBefore(BatchStatus status, Instant instant);

    List<Batch> findByTicketTypeIdOrderBySequenceAsc(UUID ticketTypeId);

    boolean existsByTicketTypeId(UUID ticketTypeId);

    List<Batch> findByStatus(BatchStatus status);
}
