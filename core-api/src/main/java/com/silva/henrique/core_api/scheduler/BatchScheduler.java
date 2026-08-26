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
}
