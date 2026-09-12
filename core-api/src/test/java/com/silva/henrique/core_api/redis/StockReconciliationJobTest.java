package com.silva.henrique.core_api.redis;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.silva.henrique.core_api.domain.batch.Batch;
import com.silva.henrique.core_api.domain.batch.BatchRepository;
import com.silva.henrique.core_api.domain.batch.BatchStatus;
import com.silva.henrique.core_api.domain.order.OrderRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class StockReconciliationJobTest {

    @Mock
    private BatchRepository batchRepository;

    @Mock
    private OrderRepository orderRepository;

    @Mock
    private StringRedisTemplate redisTemplate;

    @Mock
    private ValueOperations<String, String> valueOperations;

    private StockReconciliationJob job;
    private ListAppender<ILoggingEvent> appender;
    private Logger logger;

    @BeforeEach
    void setUp() {
        job = new StockReconciliationJob(batchRepository, orderRepository, redisTemplate);
        lenient().when(redisTemplate.opsForValue()).thenReturn(valueOperations);

        logger = (Logger) LoggerFactory.getLogger(StockReconciliationJob.class);
        appender = new ListAppender<>();
        appender.start();
        logger.addAppender(appender);
    }

    @AfterEach
    void tearDown() {
        logger.detachAppender(appender);
    }

    private Batch activeBatch(UUID id, int quantityAvailable) {
        Batch batch = new Batch(UUID.randomUUID(), "Lote", 1, BigDecimal.TEN, 100, Instant.now(), null);
        batch.setId(id);
        batch.setQuantityAvailable(quantityAvailable);
        batch.setStatus(BatchStatus.ACTIVE);
        return batch;
    }

    @Test
    void redisBateComPostgresMenosPendentes_naoAlerta() {
        UUID batchId = UUID.randomUUID();
        when(batchRepository.findByStatus(BatchStatus.ACTIVE)).thenReturn(List.of(activeBatch(batchId, 50)));
        when(orderRepository.sumPendingQuantityGroupedByBatch()).thenReturn(List.of(pending(batchId, 5L)));
        when(valueOperations.get("batch:" + batchId + ":available")).thenReturn("45");

        job.reconcile();

        assertThat(appender.list).isEmpty();
    }

    @Test
    void redisDivergeDoEsperado_alertaComOsNumeros() {
        UUID batchId = UUID.randomUUID();
        when(batchRepository.findByStatus(BatchStatus.ACTIVE)).thenReturn(List.of(activeBatch(batchId, 50)));
        when(orderRepository.sumPendingQuantityGroupedByBatch()).thenReturn(List.of());
        when(valueOperations.get("batch:" + batchId + ":available")).thenReturn("40");

        job.reconcile();

        assertThat(appender.list).anyMatch(event -> event.getFormattedMessage().contains("divergência"));
    }

    @Test
    void loteAtivoSemContadorNoRedis_alerta() {
        UUID batchId = UUID.randomUUID();
        when(batchRepository.findByStatus(BatchStatus.ACTIVE)).thenReturn(List.of(activeBatch(batchId, 50)));
        when(orderRepository.sumPendingQuantityGroupedByBatch()).thenReturn(List.of());
        when(valueOperations.get("batch:" + batchId + ":available")).thenReturn(null);

        job.reconcile();

        assertThat(appender.list).anyMatch(event -> event.getFormattedMessage().contains("não tem contador no Redis"));
    }

    private OrderRepository.PendingQuantityByBatch pending(UUID batchId, long quantity) {
        return new OrderRepository.PendingQuantityByBatch() {
            @Override
            public UUID getBatchId() {
                return batchId;
            }

            @Override
            public Long getPendingQuantity() {
                return quantity;
            }
        };
    }
}
