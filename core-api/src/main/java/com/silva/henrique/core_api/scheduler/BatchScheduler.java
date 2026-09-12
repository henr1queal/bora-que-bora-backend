package com.silva.henrique.core_api.scheduler;

import com.silva.henrique.core_api.domain.batch.Batch;
import com.silva.henrique.core_api.domain.batch.BatchStatus;
import com.silva.henrique.core_api.service.BatchService;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;

/**
 * Processo único numa VPS — @Scheduled simples é suficiente, sem Quartz/ShedLock.
 */
@Component
public class BatchScheduler {

    private final BatchService batchService;

    public BatchScheduler(BatchService batchService) {
        this.batchService = batchService;
    }

    @Scheduled(fixedDelayString = "${batch.scheduler.fixed-delay-ms}")
    public void closeExpiredActiveBatches() {
        for (Batch batch : batchService.findActiveEndingBefore(Instant.now())) {
            batchService.rollover(batch.getId(), BatchStatus.CLOSED);
        }
    }

    /**
     * Vendas param quando o EVENTO começa, mesmo que o lote não tenha endsAt configurado (ou ainda
     * não tenha chegado nele) — não faz sentido vender ingresso pra um evento que já está rolando.
     */
    @Scheduled(fixedDelayString = "${batch.scheduler.fixed-delay-ms}")
    public void closeActiveBatchesOfStartedEvents() {
        for (Batch batch : batchService.findActiveForEventsStartingBefore(Instant.now())) {
            batchService.closePermanently(batch.getId());
        }
    }
}
