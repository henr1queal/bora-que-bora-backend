package br.com.silva.henrique.workerbookings.service;

import br.com.silva.henrique.workerbookings.domain.BatchStockRepository;
import br.com.silva.henrique.workerbookings.domain.BatchStockView;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/**
 * Único ponto que credita estoque de volta num lote (estorno) — trava a linha (findByIdForUpdate)
 * antes de ler+somar+gravar, pra nunca deixar quantityAvailable passar de quantityTotal mesmo sob
 * concorrência (dois estornos do mesmo lote quase ao mesmo tempo). Extraído do RefundService pra um
 * bean próprio de propósito: @Transactional só funciona de verdade em chamada externa via proxy do
 * Spring — um método privado dentro do próprio RefundService chamando a si mesmo não seria
 * interceptado, e o lock precisa durar do SELECT ... FOR UPDATE até o SAVE, não só a leitura.
 */
@Service
public class BatchStockCreditService {

    private static final Logger log = LoggerFactory.getLogger(BatchStockCreditService.class);

    private final BatchStockRepository batchStockRepository;
    private final StringRedisTemplate redisTemplate;

    public BatchStockCreditService(BatchStockRepository batchStockRepository, StringRedisTemplate redisTemplate) {
        this.batchStockRepository = batchStockRepository;
        this.redisTemplate = redisTemplate;
    }

    /** Credita num lote já ACTIVE. Devolve o quantityAvailable resultante (já limitado ao total). */
    @Transactional
    public int creditActiveBatch(UUID batchId, int quantity, UUID orderId) {
        BatchStockView locked = batchStockRepository.findByIdForUpdate(batchId).orElseThrow();
        int novoDisponivel = applyCap(locked, quantity, orderId);
        batchStockRepository.save(locked);
        redisTemplate.opsForValue().set(availableKey(batchId), String.valueOf(novoDisponivel));
        return novoDisponivel;
    }

    /**
     * Reverte um esgotamento (equivalente a Batch.reopen() do core-api, aplicado direto na tabela
     * compartilhada — worker-bookings não tem acesso ao processo do core-api pra chamar o método
     * Java) e credita a quantidade nele. Espelha o contrato de Redis que
     * BatchRedisPublisher.republishActiveBatchPointer usa no core-api.
     */
    @Transactional
    public BatchStockView reopenAndCredit(UUID batchId, int quantity, UUID orderId) {
        BatchStockView locked = batchStockRepository.findByIdForUpdate(batchId).orElseThrow();
        locked.setStatus("ACTIVE");
        locked.setSoldOutAt(null);
        int novoDisponivel = applyCap(locked, quantity, orderId);
        batchStockRepository.save(locked);

        redisTemplate.opsForValue().set(priceKey(batchId), locked.getPrice().toPlainString());
        redisTemplate.opsForValue().set(availableKey(batchId), String.valueOf(novoDisponivel));
        redisTemplate.opsForValue().set(activeBatchKey(locked.getTicketTypeId()), batchId.toString());
        return locked;
    }

    /** Soma em memória (linha já travada pelo chamador) sem nunca deixar passar do total; loga se limitou. */
    private int applyCap(BatchStockView batch, int quantity, UUID orderId) {
        int somado = batch.getQuantityAvailable() + quantity;
        int limitado = Math.min(somado, batch.getQuantityTotal());
        if (somado > batch.getQuantityTotal()) {
            log.warn("Pedido {} — crédito de estorno ({} unidade(s)) no lote {} passaria de {} disponível(is) "
                    + "pro total de {}; limitado a {}.",
                    orderId, quantity, batch.getId(), somado, batch.getQuantityTotal(), limitado);
        }
        batch.setQuantityAvailable(limitado);
        return limitado;
    }

    private String availableKey(UUID batchId) {
        return "batch:" + batchId + ":available";
    }

    private String priceKey(UUID batchId) {
        return "batch:" + batchId + ":price";
    }

    private String activeBatchKey(UUID ticketTypeId) {
        return "ticketType:" + ticketTypeId + ":activeBatch";
    }
}
