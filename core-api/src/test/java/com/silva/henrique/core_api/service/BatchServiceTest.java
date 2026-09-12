package com.silva.henrique.core_api.service;

import com.silva.henrique.core_api.domain.batch.Batch;
import com.silva.henrique.core_api.domain.batch.BatchRepository;
import com.silva.henrique.core_api.domain.batch.BatchStatus;
import com.silva.henrique.core_api.domain.event.Event;
import com.silva.henrique.core_api.domain.tickettype.TicketType;
import com.silva.henrique.core_api.domain.tickettype.TicketTypeRepository;
import com.silva.henrique.core_api.redis.BatchRedisPublisher;
import org.springframework.test.util.ReflectionTestUtils;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BatchServiceTest {

    @Mock
    private BatchRepository batchRepository;

    @Mock
    private TicketTypeService ticketTypeService;

    @Mock
    private TicketTypeRepository ticketTypeRepository;

    @Mock
    private EventService eventService;

    @Mock
    private BatchRedisPublisher batchRedisPublisher;

    private BatchService batchService;

    private Batch batch(UUID ticketTypeId, BatchStatus status) {
        Batch batch = new Batch(ticketTypeId, "Lote 1", 1, BigDecimal.TEN, 1, Instant.now(), null);
        batch.setId(UUID.randomUUID());
        batch.setStatus(status);
        if (status == BatchStatus.SOLD_OUT) {
            batch.setSoldOutAt(Instant.now());
        }
        return batch;
    }

    @org.junit.jupiter.api.BeforeEach
    void setUp() {
        batchService = new BatchService(batchRepository, ticketTypeService, ticketTypeRepository, eventService,
                batchRedisPublisher);
    }

    @Test
    void loteEsgotadoSemLoteSeguinteAtivo_reabreEPublicaNoRedis() {
        UUID ticketTypeId = UUID.randomUUID();
        Batch soldOut = batch(ticketTypeId, BatchStatus.SOLD_OUT);
        when(batchRepository.findByIdForUpdate(soldOut.getId())).thenReturn(Optional.of(soldOut));
        when(batchRepository.findFirstByTicketTypeIdAndStatusOrderBySequenceAsc(ticketTypeId, BatchStatus.ACTIVE))
                .thenReturn(Optional.empty());

        batchService.reopenIfSoldOutAndNoNewerActive(soldOut.getId());

        assertThat(soldOut.getStatus()).isEqualTo(BatchStatus.ACTIVE);
        assertThat(soldOut.getSoldOutAt()).isNull();
        verify(batchRedisPublisher).republishActiveBatchPointer(soldOut);
    }

    @Test
    void loteEsgotadoComLoteSeguinteJaAtivo_naoReabreEMantemSoldOut() {
        UUID ticketTypeId = UUID.randomUUID();
        Batch soldOut = batch(ticketTypeId, BatchStatus.SOLD_OUT);
        Batch next = batch(ticketTypeId, BatchStatus.ACTIVE);
        when(batchRepository.findByIdForUpdate(soldOut.getId())).thenReturn(Optional.of(soldOut));
        when(batchRepository.findFirstByTicketTypeIdAndStatusOrderBySequenceAsc(ticketTypeId, BatchStatus.ACTIVE))
                .thenReturn(Optional.of(next));

        batchService.reopenIfSoldOutAndNoNewerActive(soldOut.getId());

        assertThat(soldOut.getStatus()).isEqualTo(BatchStatus.SOLD_OUT);
        verify(batchRedisPublisher, never()).republishActiveBatchPointer(any());
    }

    @Test
    void loteJaNaoEstaMaisSoldOut_ignoraIdempotente() {
        UUID ticketTypeId = UUID.randomUUID();
        Batch active = batch(ticketTypeId, BatchStatus.ACTIVE);
        when(batchRepository.findByIdForUpdate(active.getId())).thenReturn(Optional.of(active));

        batchService.reopenIfSoldOutAndNoNewerActive(active.getId());

        verify(batchRepository, never()).findFirstByTicketTypeIdAndStatusOrderBySequenceAsc(any(), any());
        verify(batchRedisPublisher, never()).republishActiveBatchPointer(any());
    }

    @Test
    void closePermanently_loteAtivo_fechaELimpaRedisSemAtivarProximo() {
        UUID ticketTypeId = UUID.randomUUID();
        Batch active = batch(ticketTypeId, BatchStatus.ACTIVE);
        when(batchRepository.findByIdForUpdate(active.getId())).thenReturn(Optional.of(active));

        batchService.closePermanently(active.getId());

        assertThat(active.getStatus()).isEqualTo(BatchStatus.CLOSED);
        verify(batchRedisPublisher).clearActiveBatch(ticketTypeId, active.getId());
        // não deve nem consultar se existe próximo lote agendado — o evento já começou, não tem "próximo preço"
        verify(batchRepository, never()).findFirstByTicketTypeIdAndStatusOrderBySequenceAsc(any(), any());
    }

    @Test
    void closeSales_fechaOLoteAtivoDeCadaTipoDeIngressoDoEvento() {
        UUID eventId = UUID.randomUUID();
        UUID companyId = UUID.randomUUID();
        Event event = new Event(companyId, "Show", "<p>x</p>",
                com.silva.henrique.core_api.domain.event.BrazilianState.AL, "Maceió", "Rua X", Instant.now());
        ReflectionTestUtils.setField(event, "id", eventId);
        when(eventService.findOrThrow(eventId)).thenReturn(event);

        TicketType pista = new TicketType(eventId, "Pista", 0);
        ReflectionTestUtils.setField(pista, "id", UUID.randomUUID());
        when(ticketTypeRepository.findByEventIdOrderByDisplayOrderAsc(eventId)).thenReturn(List.of(pista));

        Batch active = batch(pista.getId(), BatchStatus.ACTIVE);
        when(batchRepository.findFirstByTicketTypeIdAndStatusOrderBySequenceAsc(pista.getId(), BatchStatus.ACTIVE))
                .thenReturn(Optional.of(active));
        when(batchRepository.findByIdForUpdate(active.getId())).thenReturn(Optional.of(active));

        batchService.closeSales(eventId, companyId);

        assertThat(active.getStatus()).isEqualTo(BatchStatus.CLOSED);
        verify(eventService).requireOwnerOrRoot(event, companyId);
    }

    @Test
    void closePermanently_loteJaNaoEstaAtivo_ignoraIdempotente() {
        UUID ticketTypeId = UUID.randomUUID();
        Batch closed = batch(ticketTypeId, BatchStatus.CLOSED);
        when(batchRepository.findByIdForUpdate(closed.getId())).thenReturn(Optional.of(closed));

        batchService.closePermanently(closed.getId());

        verify(batchRedisPublisher, never()).clearActiveBatch(any(), any());
    }
}
