package com.silva.henrique.core_api.domain.order;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface OrderRepository extends JpaRepository<Order, UUID> {

    Page<Order> findByBuyerUserIdOrderByCreatedAtDesc(UUID buyerUserId, Pageable pageable);

    Page<Order> findByEventIdOrderByCreatedAtDesc(UUID eventId, Pageable pageable);
}
