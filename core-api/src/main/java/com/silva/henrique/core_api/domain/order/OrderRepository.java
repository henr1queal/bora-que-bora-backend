package com.silva.henrique.core_api.domain.order;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public interface OrderRepository extends JpaRepository<Order, UUID> {

    /**
     * "Meus pedidos" do comprador — nunca mostra pedido que nunca chegou a ser pago de verdade
     * (FAILED: checkout que não deu certo; CANCELLED: evento cancelado antes de qualquer cobrança).
     * PENDING continua visível (ainda pode virar PAID), assim como PAID/REFUNDED/REFUND_FAILED
     * (todos só alcançáveis a partir de PAID — nunca reabertos a partir de um pedido nunca-pago).
     */
    Page<Order> findByBuyerUserIdAndStatusNotInOrderByCreatedAtDesc(UUID buyerUserId, List<String> excludedStatuses,
                                                                     Pageable pageable);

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

    /** Agregado por status pra tela de estatísticas do evento — uma linha por status presente. */
    @Query("select o.status as status, count(o) as orderCount, coalesce(sum(o.quantity), 0) as ticketCount, " +
            "coalesce(sum(o.subtotalAmount), 0) as subtotalSum from Order o where o.eventId = :eventId " +
            "group by o.status")
    List<EventStatsRow> aggregateByEventId(@Param("eventId") UUID eventId);

    interface EventStatsRow {
        String getStatus();
        Long getOrderCount();
        Long getTicketCount();
        BigDecimal getSubtotalSum();
    }

    /**
     * Faturamento da plataforma inteira — só PAID: REFUNDED devolve o valor total (inclusive a
     * taxa de serviço) e reverte o split automaticamente na Asaas, então não é mais lucro; PENDING
     * ainda não é dinheiro de verdade; FAILED/CANCELLED nunca chegaram a ser cobrados.
     */
    @Query("select count(o) as orderCount, coalesce(sum(o.quantity), 0) as ticketCount, " +
            "coalesce(sum(o.subtotalAmount), 0) as producerPayoutSum, " +
            "coalesce(sum(o.serviceFeeAmount), 0) as platformProfitSum, " +
            "coalesce(sum(o.totalAmount), 0) as grossRevenueSum " +
            "from Order o where o.status = 'PAID'")
    PlatformStatsRow aggregatePaidGlobal();

    interface PlatformStatsRow {
        Long getOrderCount();
        Long getTicketCount();
        BigDecimal getProducerPayoutSum();
        BigDecimal getPlatformProfitSum();
        BigDecimal getGrossRevenueSum();
    }

    /** Estatística de cupom — só pedidos PAID contam (é venda de verdade, não tentativa). */
    @Query("select count(o) from Order o where o.eventId = :eventId and o.status = 'PAID' and o.couponCode is not null")
    long countPaidOrdersWithCoupon(@Param("eventId") UUID eventId);

    @Query("select coalesce(sum(o.discountAmount), 0) from Order o where o.eventId = :eventId and o.status = 'PAID'")
    BigDecimal sumDiscountForPaidOrders(@Param("eventId") UUID eventId);

    /**
     * Comissão de divulgador — só pedidos PAID contam. O percentual em si (variável por
     * divulgador) é aplicado depois, em Java (ReferrerService), sobre subtotalSum aqui agregado.
     */
    @Query("select o.referrerId as referrerId, count(o) as orderCount, coalesce(sum(o.subtotalAmount), 0) as subtotalSum " +
            "from Order o where o.eventId = :eventId and o.status = 'PAID' and o.referrerId is not null " +
            "group by o.referrerId")
    List<ReferrerStatsRow> aggregateReferrerStatsByEventId(@Param("eventId") UUID eventId);

    interface ReferrerStatsRow {
        UUID getReferrerId();
        Long getOrderCount();
        BigDecimal getSubtotalSum();
    }
}
