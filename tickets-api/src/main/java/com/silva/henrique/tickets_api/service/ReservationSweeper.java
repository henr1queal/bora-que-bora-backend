package com.silva.henrique.tickets_api.service;

import org.springframework.data.redis.core.Cursor;
import org.springframework.data.redis.core.ScanOptions;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;

/**
 * TTL nativo do Redis não serve aqui: ao expirar, a chave some antes de dar pra ler batchId/quantity
 * pra devolver o estoque. Por isso o hold não tem TTL — esse sweeper varre e libera manualmente.
 */
@Component
public class ReservationSweeper {

    private final StringRedisTemplate redisTemplate;
    private final ReservationService reservationService;

    public ReservationSweeper(StringRedisTemplate redisTemplate, ReservationService reservationService) {
        this.redisTemplate = redisTemplate;
        this.reservationService = reservationService;
    }

    @Scheduled(fixedDelayString = "${reservation.sweeper.fixed-delay-ms}")
    public void releaseExpiredHolds() {
        long now = Instant.now().toEpochMilli();
        ScanOptions options = ScanOptions.scanOptions().match("reservation:*").count(200).build();

        try (Cursor<String> cursor = redisTemplate.scan(options)) {
            while (cursor.hasNext()) {
                String key = cursor.next();
                Object expiresAt = redisTemplate.opsForHash().get(key, "expiresAt");
                if (expiresAt != null && Long.parseLong((String) expiresAt) < now) {
                    reservationService.releaseIfExpired(key);
                }
            }
        }
    }
}
