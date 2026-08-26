package br.com.silva.henrique.workerbookings.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface OrderRepository extends JpaRepository<Order, UUID> {

    Optional<Order> findBySourceReservationId(UUID sourceReservationId);

    List<Order> findByEventIdAndStatusIn(UUID eventId, List<String> statuses);
}
