package com.silva.henrique.core_api.redis;

import com.silva.henrique.core_api.domain.batch.Batch;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.util.UUID;

/**
 * core-api é o único escritor deste espelho — tickets-api (hot path) só lê/decrementa.
 * Convenção de chaves (contrato entre os dois módulos, documentada também no plano):
 *   ticketType:{ticketTypeId}:activeBatch -> batchId
 *   batch:{batchId}:available             -> inteiro
 *   batch:{batchId}:price                 -> BigDecimal.toPlainString()
 */
@Component
public class BatchRedisPublisher {

    private final StringRedisTemplate redisTemplate;

    public BatchRedisPublisher(StringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    public void publishActiveBatch(Batch batch) {
        redisTemplate.opsForValue().set(priceKey(batch.getId()), batch.getPrice().toPlainString());
        redisTemplate.opsForValue().set(availableKey(batch.getId()), String.valueOf(batch.getQuantityAvailable()));
        redisTemplate.opsForValue().set(activeBatchKey(batch.getTicketTypeId()), batch.getId().toString());
    }

    public void retireBatch(UUID batchId) {
        redisTemplate.delete(availableKey(batchId));
        redisTemplate.delete(priceKey(batchId));
    }

    public void clearActiveBatch(UUID ticketTypeId, UUID batchId) {
        redisTemplate.delete(activeBatchKey(ticketTypeId));
        retireBatch(batchId);
    }

    private String activeBatchKey(UUID ticketTypeId) {
        return "ticketType:" + ticketTypeId + ":activeBatch";
    }

    private String availableKey(UUID batchId) {
        return "batch:" + batchId + ":available";
    }

    private String priceKey(UUID batchId) {
        return "batch:" + batchId + ":price";
    }
}
