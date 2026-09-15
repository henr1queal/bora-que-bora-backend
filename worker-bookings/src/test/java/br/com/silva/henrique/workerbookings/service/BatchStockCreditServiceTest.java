package br.com.silva.henrique.workerbookings.service;

import br.com.silva.henrique.workerbookings.domain.BatchStockRepository;
import br.com.silva.henrique.workerbookings.domain.BatchStockView;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BatchStockCreditServiceTest {

    @Mock
    private BatchStockRepository batchStockRepository;

    @Mock
    private StringRedisTemplate redisTemplate;

    @Mock
    private ValueOperations<String, String> valueOperations;

    private BatchStockCreditService creditService;

    private BatchStockView batchOf(int available, int total) {
        BatchStockView batch = new BatchStockView();
        ReflectionTestUtils.setField(batch, "id", UUID.randomUUID());
        ReflectionTestUtils.setField(batch, "ticketTypeId", UUID.randomUUID());
        ReflectionTestUtils.setField(batch, "price", new BigDecimal("30.99"));
        ReflectionTestUtils.setField(batch, "quantityAvailable", available);
        ReflectionTestUtils.setField(batch, "quantityTotal", total);
        ReflectionTestUtils.setField(batch, "status", "ACTIVE");
        return batch;
    }

    private void setUp() {
        creditService = new BatchStockCreditService(batchStockRepository, redisTemplate);
        lenient().when(redisTemplate.opsForValue()).thenReturn(valueOperations);
    }

    @Test
    void creditActiveBatch_dentroDoTotal_somaNormalmente() {
        setUp();
        BatchStockView batch = batchOf(15, 20);
        when(batchStockRepository.findByIdForUpdate(batch.getId())).thenReturn(Optional.of(batch));

        int resultado = creditService.creditActiveBatch(batch.getId(), 3, UUID.randomUUID());

        assertThat(resultado).isEqualTo(18);
        assertThat(batch.getQuantityAvailable()).isEqualTo(18);
        verify(valueOperations).set("batch:" + batch.getId() + ":available", "18");
    }

    /** Regressão do bug real: 2 créditos de 2 e mais tarde 20 num lote de 20 não podia virar "32/20". */
    @Test
    void creditActiveBatch_passariaDoTotal_limitaAoTotal() {
        setUp();
        BatchStockView batch = batchOf(19, 20);
        when(batchStockRepository.findByIdForUpdate(batch.getId())).thenReturn(Optional.of(batch));

        int resultado = creditService.creditActiveBatch(batch.getId(), 5, UUID.randomUUID());

        assertThat(resultado).isEqualTo(20);
        assertThat(batch.getQuantityAvailable()).isEqualTo(20);
        verify(valueOperations).set("batch:" + batch.getId() + ":available", "20");
    }

    @Test
    void reopenAndCredit_reativaOLoteELimitaAoTotal() {
        setUp();
        BatchStockView batch = batchOf(0, 20);
        ReflectionTestUtils.setField(batch, "status", "SOLD_OUT");
        ReflectionTestUtils.setField(batch, "soldOutAt", java.time.Instant.now());
        when(batchStockRepository.findByIdForUpdate(batch.getId())).thenReturn(Optional.of(batch));

        BatchStockView resultado = creditService.reopenAndCredit(batch.getId(), 25, UUID.randomUUID());

        assertThat(resultado.getStatus()).isEqualTo("ACTIVE");
        assertThat(resultado.getSoldOutAt()).isNull();
        assertThat(resultado.getQuantityAvailable()).isEqualTo(20);
        verify(valueOperations).set(eq("batch:" + batch.getId() + ":price"), eq("30.99"));
        verify(valueOperations).set(eq("batch:" + batch.getId() + ":available"), eq("20"));
        verify(valueOperations).set(eq("ticketType:" + batch.getTicketTypeId() + ":activeBatch"), eq(batch.getId().toString()));
    }
}
