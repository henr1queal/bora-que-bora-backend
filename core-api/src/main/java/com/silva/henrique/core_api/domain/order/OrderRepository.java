package com.silva.henrique.core_api.domain.order;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.UUID;

public interface OrderRepository extends JpaRepository<Order, UUID> {

    Page<Order> findByBuyerUserIdOrderByCreatedAtDesc(UUID buyerUserId, Pageable pageable);

    Page<Order> findByEventIdOrderByCreatedAtDesc(UUID eventId, Pageable pageable);

    /**
     * Quantidade "em voo" por lote — pedidos PENDING ainda não confirmados pelo webhook da Asaas.
     * Usado pela reconciliação Redis↔Postgres: o Redis já decrementou essa quantidade na hora da
     * reserva, mas o Postgres (quantityAvailable do Batch) só desconta quando o pedido é pago.
     */
    @Query("select o.batchId as batchId, sum(o.quantity) as pendingQuantity from Order o " +
            "where o.status = 'PENDING' group by o.batchId")
    List<PendingQuantityByBatch> sumPendingQuantityGroupedByBatch();

    interface PendingQuantityByBatch {
        UUID getBatchId();
        Long getPendingQuantity();
    }
}
