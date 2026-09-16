package com.silva.henrique.core_api.service;

import com.silva.henrique.core_api.domain.batch.Batch;
import com.silva.henrique.core_api.domain.batch.BatchRepository;
import com.silva.henrique.core_api.domain.batch.BatchStatus;
import com.silva.henrique.core_api.domain.event.Event;
import com.silva.henrique.core_api.domain.event.EventStatus;
import com.silva.henrique.core_api.domain.tickettype.TicketType;
import com.silva.henrique.core_api.domain.tickettype.TicketTypeRepository;
import com.silva.henrique.core_api.redis.BatchRedisPublisher;
import com.silva.henrique.core_api.web.dto.BatchInput;
import com.silva.henrique.core_api.web.dto.BatchOutput;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static org.springframework.http.HttpStatus.CONFLICT;
import static org.springframework.http.HttpStatus.NOT_FOUND;

@Service
public class BatchService {

    private static final Logger log = LoggerFactory.getLogger(BatchService.class);

    private final BatchRepository batchRepository;
    private final TicketTypeService ticketTypeService;
    private final TicketTypeRepository ticketTypeRepository;
    private final EventService eventService;
    private final BatchRedisPublisher batchRedisPublisher;
    private final BigDecimal serviceFeePercentage;
    private final BigDecimal asaasFixedFee;
    private final BigDecimal minCheckoutTotal;
    private final BigDecimal minPlatformMargin;
    private final BigDecimal minViablePrice;

    public BatchService(BatchRepository batchRepository, TicketTypeService ticketTypeService,
                         TicketTypeRepository ticketTypeRepository, EventService eventService,
                         BatchRedisPublisher batchRedisPublisher,
                         @Value("${pricing.service-fee-percentage}") BigDecimal serviceFeePercentage,
                         @Value("${pricing.asaas-fixed-fee}") BigDecimal asaasFixedFee,
                         @Value("${pricing.min-checkout-total}") BigDecimal minCheckoutTotal,
                         @Value("${pricing.min-platform-margin}") BigDecimal minPlatformMargin) {
        this.batchRepository = batchRepository;
        this.ticketTypeService = ticketTypeService;
        this.ticketTypeRepository = ticketTypeRepository;
        this.eventService = eventService;
        this.batchRedisPublisher = batchRedisPublisher;
        this.serviceFeePercentage = serviceFeePercentage;
        this.asaasFixedFee = asaasFixedFee;
        this.minCheckoutTotal = minCheckoutTotal;
        this.minPlatformMargin = minPlatformMargin;
        this.minViablePrice = computeMinViablePrice(serviceFeePercentage, asaasFixedFee, minCheckoutTotal, minPlatformMargin);
    }

    /**
     * Só pra mostrar um número simples na mensagem de erro — a validação de verdade continua em
     * requireViablePrice, sobre o preço específico digitado (essa conta aqui é o "pior caso" que
     * resolve as duas regras pra cima, arredondado sempre pra cima pra nunca sugerir um valor que na
     * prática ainda falha por causa de arredondamento).
     */
    private static BigDecimal computeMinViablePrice(BigDecimal serviceFeePercentage, BigDecimal asaasFixedFee,
                                                      BigDecimal minCheckoutTotal, BigDecimal minPlatformMargin) {
        BigDecimal feeRate = serviceFeePercentage.divide(BigDecimal.valueOf(100), 10, RoundingMode.HALF_UP);
        BigDecimal minByMargin = asaasFixedFee.add(minPlatformMargin).divide(feeRate, 2, RoundingMode.CEILING);
        BigDecimal minByCheckoutTotal = minCheckoutTotal.divide(BigDecimal.ONE.add(feeRate), 2, RoundingMode.CEILING);
        return minByMargin.max(minByCheckoutTotal);
    }

    /**
     * Sem isso, um preço baixo passa na criação do lote mas todo checkout falha na Asaas (confirmado
     * ao vivo: R$1,10/unidade rejeitado por ferir as duas regras abaixo simultaneamente). Calculado
     * sempre pro pior caso (quantidade=1), que é sempre o mais restritivo já que as duas grandezas
     * escalam proporcionalmente com a quantidade. Exige mais que só "taxa de serviço > tarifa da
     * Asaas": exige uma margem líquida mínima de verdade, senão um lote no limite exato dava lucro
     * líquido ~zero por unidade (revisão do cálculo de taxa, sem mudar o modelo — a taxa continua
     * sendo cobrada do comprador, como já era, só a validação de viabilidade ficou mais realista).
     */
    private void requireViablePrice(BigDecimal unitPrice) {
        BigDecimal serviceFee = unitPrice.multiply(serviceFeePercentage)
                .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
        BigDecimal total = unitPrice.add(serviceFee);
        BigDecimal netMargin = serviceFee.subtract(asaasFixedFee);
        if (total.compareTo(minCheckoutTotal) < 0 || netMargin.compareTo(minPlatformMargin) < 0) {
            throw new ResponseStatusException(BAD_REQUEST,
                    "O valor mínimo por ingresso é R$" + minViablePrice.toPlainString().replace('.', ',')
                            + " — abaixo disso a cobrança não é viável pro gateway de pagamento. Aumente o "
                            + "preço do lote.");
        }
    }

    @Transactional
    public BatchOutput create(UUID ticketTypeId, UUID currentUserCompanyId, BatchInput input) {
        TicketType ticketType = ticketTypeService.findOrThrow(ticketTypeId);
        Event event = ticketTypeService.requireOwner(ticketType, currentUserCompanyId);
        eventService.requireDraft(event);
        requireViablePrice(input.price());

        boolean sequenceTaken = batchRepository.findByTicketTypeIdOrderBySequenceAsc(ticketTypeId).stream()
                .anyMatch(b -> b.getSequence() == input.sequence());
        if (sequenceTaken) {
            throw new ResponseStatusException(CONFLICT, "Já existe um lote com essa sequência para este tipo de ingresso.");
        }

        Batch batch = new Batch(ticketTypeId, input.name(), input.sequence(), input.price(),
                input.quantityTotal(), input.startsAt(), input.endsAt());

        boolean hasActiveBatch = batchRepository
                .findFirstByTicketTypeIdAndStatusOrderBySequenceAsc(ticketTypeId, BatchStatus.ACTIVE)
                .isPresent();

        if (!hasActiveBatch) {
            batch.activate();
        }

        batchRepository.save(batch);

        if (!hasActiveBatch) {
            batchRedisPublisher.publishActiveBatch(batch);
        }

        return toOutput(batch);
    }

    /**
     * Sem dono: só lista se o evento já estiver PUBLISHED (aí mostra todos os lotes,
     * inclusive SOLD_OUT/CLOSED — visitante anônimo vê o histórico completo do evento).
     * Dono vê tudo, mesmo com o evento ainda em DRAFT.
     */
    public List<BatchOutput> listByTicketType(UUID ticketTypeId, UUID currentUserCompanyId) {
        TicketType ticketType = ticketTypeService.findOrThrow(ticketTypeId);
        Event event = eventService.findOrThrow(ticketType.getEventId());
        if (event.getStatus() != EventStatus.PUBLISHED) {
            ticketTypeService.requireOwner(ticketType, currentUserCompanyId);
        }

        return batchRepository.findByTicketTypeIdOrderBySequenceAsc(ticketTypeId).stream()
                .map(this::toOutput)
                .toList();
    }

    @Transactional
    public BatchOutput update(UUID id, UUID currentUserCompanyId, BatchInput input) {
        Batch batch = findOrThrow(id);
        TicketType ticketType = ticketTypeService.findOrThrow(batch.getTicketTypeId());
        Event event = ticketTypeService.requireOwner(ticketType, currentUserCompanyId);
        eventService.requireDraft(event);
        requireViablePrice(input.price());

        if (batch.getStatus() != BatchStatus.SCHEDULED) {
            throw new ResponseStatusException(CONFLICT, "Só é possível editar um lote antes dele ser ativado.");
        }

        batch.setName(input.name());
        batch.setSequence(input.sequence());
        batch.setPrice(input.price());
        batch.setQuantityTotal(input.quantityTotal());
        batch.setQuantityAvailable(input.quantityTotal());
        batch.setStartsAt(input.startsAt());
        batch.setEndsAt(input.endsAt());
        return toOutput(batch);
    }

    /** Virada manual — encerra o lote ACTIVE atual do tipo de ingresso e ativa o próximo, independente de data/estoque. */
    @Transactional
    public BatchOutput activateNext(UUID ticketTypeId, UUID currentUserCompanyId) {
        TicketType ticketType = ticketTypeService.findOrThrow(ticketTypeId);
        ticketTypeService.requireOwner(ticketType, currentUserCompanyId);

        Batch active = batchRepository.findFirstByTicketTypeIdAndStatusOrderBySequenceAsc(ticketTypeId, BatchStatus.ACTIVE)
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Não há lote ativo para este tipo de ingresso."));

        rollover(active.getId(), BatchStatus.CLOSED);
        return toOutput(findOrThrow(active.getId()));
    }

    /**
     * Único ponto que fecha um lote e ativa o próximo — reaproveitado pelos 3 gatilhos
     * (esgotamento via Kafka, virada por data via scheduler, virada manual via endpoint).
     * Idempotente: se o lote já não está mais ACTIVE, é um retry/redelivery — não faz nada.
     */
    @Transactional
    public void rollover(UUID currentBatchId, BatchStatus terminalStatus) {
        Batch current = batchRepository.findByIdForUpdate(currentBatchId).orElseThrow();
        if (current.getStatus() != BatchStatus.ACTIVE) {
            return;
        }

        current.close(terminalStatus);

        Optional<Batch> next = batchRepository.findFirstByTicketTypeIdAndStatusOrderBySequenceAsc(
                current.getTicketTypeId(), BatchStatus.SCHEDULED);

        if (next.isPresent()) {
            Batch nextBatch = next.get();
            nextBatch.activate();
            batchRedisPublisher.publishActiveBatch(nextBatch);
            batchRedisPublisher.retireBatch(current.getId());
        } else {
            batchRedisPublisher.clearActiveBatch(current.getTicketTypeId(), current.getId());
        }
    }

    /**
     * Contraparte do rollover automático por esgotamento: se a reserva que consumiu a última unidade
     * falhar/expirar depois do lote já ter virado SOLD_OUT, a venda não aconteceu de verdade — o lote
     * deveria voltar a ficar disponível.
     * Só reabre se (a) o lote ainda está SOLD_OUT (idempotente — redelivery ou lote fechado por outro
     * motivo não mexe em nada) e (b) nenhum lote seguinte já assumiu como ACTIVE nesse meio tempo; nesse
     * segundo caso só loga, porque reabrir criaria dois lotes ACTIVE com preços possivelmente diferentes
     * ao mesmo tempo — situação que o sistema não foi desenhado pra lidar e que exige decisão manual.
     */
    @Transactional
    public void reopenIfSoldOutAndNoNewerActive(UUID batchId) {
        Batch batch = batchRepository.findByIdForUpdate(batchId).orElseThrow();
        if (batch.getStatus() != BatchStatus.SOLD_OUT) {
            return;
        }

        boolean hasNewerActive = batchRepository
                .findFirstByTicketTypeIdAndStatusOrderBySequenceAsc(batch.getTicketTypeId(), BatchStatus.ACTIVE)
                .isPresent();
        if (hasNewerActive) {
            log.warn("Lote {} esgotou mas a reserva que zerou o estoque falhou; já existe outro lote ACTIVE "
                    + "para o tipo de ingresso {} — não reabrindo automaticamente, avalie manualmente.",
                    batchId, batch.getTicketTypeId());
            return;
        }

        batch.reopen();
        batchRedisPublisher.republishActiveBatchPointer(batch);
    }

    public List<Batch> findActiveEndingBefore(Instant instant) {
        return batchRepository.findByStatusAndEndsAtBefore(BatchStatus.ACTIVE, instant);
    }

    public List<Batch> findActiveForEventsStartingBefore(Instant instant) {
        return batchRepository.findActiveForEventsStartingBefore(instant);
    }

    /**
     * Encerra vendas antes da hora, sob ação da produtora ou do ROOT — fecha (de vez, sem ativar o
     * próximo) todo lote ACTIVE de todos os tipos de ingresso do evento.
     */
    @Transactional
    public void closeSales(UUID eventId, UUID currentUserCompanyId) {
        Event event = eventService.findOrThrow(eventId);
        eventService.requireOwnerOrRoot(event, currentUserCompanyId);
        for (TicketType ticketType : ticketTypeRepository.findByEventIdOrderByDisplayOrderAsc(eventId)) {
            batchRepository.findFirstByTicketTypeIdAndStatusOrderBySequenceAsc(ticketType.getId(), BatchStatus.ACTIVE)
                    .ifPresent(batch -> closePermanently(batch.getId()));
        }
    }

    /**
     * Fecha o lote de vez — diferente de rollover(), não ativa o próximo lote agendado. Usado quando
     * não faz sentido abrir um novo preço em seguida: o evento já começou (scheduler) ou a
     * produtora/ROOT encerrou as vendas manualmente antes da hora. Idempotente: se o lote já não está
     * mais ACTIVE, é retry/redelivery — não faz nada.
     */
    @Transactional
    public void closePermanently(UUID batchId) {
        Batch batch = batchRepository.findByIdForUpdate(batchId).orElseThrow();
        if (batch.getStatus() != BatchStatus.ACTIVE) {
            return;
        }
        batch.close(BatchStatus.CLOSED);
        batchRedisPublisher.clearActiveBatch(batch.getTicketTypeId(), batch.getId());
    }

    public Batch findOrThrow(UUID id) {
        return batchRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Lote não encontrado."));
    }

    private BatchOutput toOutput(Batch batch) {
        return new BatchOutput(batch.getId(), batch.getTicketTypeId(), batch.getName(), batch.getSequence(),
                batch.getPrice(), batch.getQuantityTotal(), batch.getQuantityAvailable(), batch.getStatus(),
                batch.getStartsAt(), batch.getEndsAt());
    }
}
