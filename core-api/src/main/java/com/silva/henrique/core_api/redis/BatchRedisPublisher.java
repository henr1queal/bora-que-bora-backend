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

    /**
     * Reabertura de lote SOLD_OUT (reserva que zerou o estoque falhou/expirou, e nenhum lote
     * seguinte assumiu). Não mexe em "available": quem devolve a unidade ao contador é o
     * release_stock.lua do tickets-api — se esta chave fosse resetada aqui a partir do Postgres,
     * a ordem de entrega entre os dois consumers do stream "order-failed" poderia fazer o contador
     * ficar errado (SET aqui + INCRBY depois = estoque duplicado).
     */
    public void republishActiveBatchPointer(Batch batch) {
        redisTemplate.opsForValue().set(priceKey(batch.getId()), batch.getPrice().toPlainString());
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
