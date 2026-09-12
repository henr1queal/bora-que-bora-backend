package com.silva.henrique.core_api.redis;

import com.silva.henrique.core_api.domain.batch.Batch;
import com.silva.henrique.core_api.domain.batch.BatchRepository;
import com.silva.henrique.core_api.domain.batch.BatchStatus;
import com.silva.henrique.core_api.domain.order.OrderRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Só visibilidade, sem correção automática — o Redis é a fonte "quente" de estoque durante a venda,
 * o Postgres (Batch.quantityAvailable) só reflete o real quando o worker-bookings confirma um pedido
 * pago. Os dois divergem legitimamente enquanto há pedidos PENDING em voo (já descontados no Redis,
 * ainda não confirmados no Postgres) — por isso a comparação desconta a quantidade pendente antes de
 * decidir se há discrepância de verdade.
 */
@Component
public class StockReconciliationJob {

    private static final Logger log = LoggerFactory.getLogger(StockReconciliationJob.class);

    private final BatchRepository batchRepository;
    private final OrderRepository orderRepository;
    private final StringRedisTemplate redisTemplate;

    public StockReconciliationJob(BatchRepository batchRepository, OrderRepository orderRepository,
                                   StringRedisTemplate redisTemplate) {
        this.batchRepository = batchRepository;
        this.orderRepository = orderRepository;
        this.redisTemplate = redisTemplate;
    }

    @Scheduled(fixedDelayString = "${stock.reconciliation.interval-ms}")
    public void reconcile() {
        Map<UUID, Long> pendingByBatch = orderRepository.sumPendingQuantityGroupedByBatch().stream()
                .collect(Collectors.toMap(
                        OrderRepository.PendingQuantityByBatch::getBatchId,
                        OrderRepository.PendingQuantityByBatch::getPendingQuantity));

        for (Batch batch : batchRepository.findByStatus(BatchStatus.ACTIVE)) {
            reconcileOne(batch, pendingByBatch.getOrDefault(batch.getId(), 0L));
        }
    }

    private void reconcileOne(Batch batch, long pendingQuantity) {
        String redisValue = redisTemplate.opsForValue().get("batch:" + batch.getId() + ":available");
        if (redisValue == null) {
            log.warn("Reconciliação de estoque: lote {} está ACTIVE mas não tem contador no Redis " +
                    "(batch:{}:available ausente).", batch.getId(), batch.getId());
            return;
        }

        long actual;
        try {
            actual = Long.parseLong(redisValue);
        } catch (NumberFormatException e) {
            log.warn("Reconciliação de estoque: valor não-numérico no Redis pro lote {} ({}).", batch.getId(), redisValue);
            return;
        }

        long expected = batch.getQuantityAvailable() - pendingQuantity;
        if (expected != actual) {
            log.warn("Reconciliação de estoque: divergência no lote {} — Redis={}, esperado={} " +
                            "(Postgres.quantityAvailable={} - pedidos PENDING={}). Diferença={}.",
                    batch.getId(), actual, expected, batch.getQuantityAvailable(), pendingQuantity, actual - expected);
        }
    }
}
