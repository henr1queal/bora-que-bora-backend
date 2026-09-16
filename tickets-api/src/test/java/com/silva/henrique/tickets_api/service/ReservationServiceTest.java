package com.silva.henrique.tickets_api.service;

import com.silva.henrique.tickets_api.records.CheckoutMessageDTO;
import com.silva.henrique.tickets_api.records.CheckoutRequestDTO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.HashOperations;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.web.server.ResponseStatusException;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ReservationServiceTest {

    @Mock
    private StringRedisTemplate redisTemplate;

    @Mock
    private RedisScript<List> reserveScript;

    @Mock
    private RedisScript<Long> releaseExpiredReservationScript;

    @Mock
    private RedisScript<Long> releaseStockScript;

    @Mock
    private CheckoutProducer checkoutProducer;

    @Mock
    private HashOperations<String, Object, Object> hashOperations;

    private ReservationService service() {
        return new ReservationService(redisTemplate, reserveScript, releaseExpiredReservationScript,
                releaseStockScript, checkoutProducer, 5L);
    }

    private CheckoutRequestDTO checkoutRequest(String reservationId, List<String> holderNames) {
        return checkoutRequest(reservationId, holderNames, null);
    }

    private CheckoutRequestDTO checkoutRequest(String reservationId, List<String> holderNames, String couponCode) {
        return new CheckoutRequestDTO(reservationId, "Comprador Teste", "comprador@teste.com", "11144477735",
                "82988887777", "Rua Teste", "10", "57000000", "Centro", holderNames, couponCode, null);
    }

    private Map<Object, Object> holdOf(int quantity) {
        Map<Object, Object> hold = new HashMap<>();
        hold.put("eventId", UUID.randomUUID().toString());
        hold.put("ticketTypeId", UUID.randomUUID().toString());
        hold.put("batchId", UUID.randomUUID().toString());
        hold.put("quantity", String.valueOf(quantity));
        hold.put("userId", "11111111-1111-1111-1111-111111111111");
        return hold;
    }

    @Test
    void releaseStock_liberaAgora_devolveTrue() {
        when(redisTemplate.execute(eq(releaseStockScript),
                eq(List.of("batch:batch-1:available", "order:order-1:stockReleased")), eq("2")))
                .thenReturn(1L);

        boolean released = service().releaseStock("order-1", "batch-1", 2);

        assertThat(released).isTrue();
    }

    @Test
    void releaseStock_jaLiberadoAntes_devolveFalse() {
        when(redisTemplate.execute(eq(releaseStockScript),
                eq(List.of("batch:batch-1:available", "order:order-1:stockReleased")), eq("2")))
                .thenReturn(0L);

        boolean released = service().releaseStock("order-1", "batch-1", 2);

        assertThat(released).isFalse();
    }

    @Test
    void checkout_quantidadeDeNomesBateComAReserva_publicaComOsNomes() {
        UUID userId = UUID.fromString("11111111-1111-1111-1111-111111111111");
        String reservationId = UUID.randomUUID().toString();
        when(redisTemplate.opsForHash()).thenReturn(hashOperations);
        when(hashOperations.entries("reservation:" + reservationId)).thenReturn(holdOf(2));

        service().checkout(checkoutRequest(reservationId, List.of("Ana Silva", "Bruno Costa")), userId);

        ArgumentCaptor<Object> captor = ArgumentCaptor.forClass(Object.class);
        verify(checkoutProducer).sendOrderToQueue(any(), captor.capture());
        CheckoutMessageDTO message = (CheckoutMessageDTO) captor.getValue();
        assertThat(message.holderNames()).containsExactly("Ana Silva", "Bruno Costa");
        verify(redisTemplate).delete("reservation:" + reservationId);
    }

    @Test
    void checkout_comCupom_repassaOCodigoNaMensagem() {
        UUID userId = UUID.fromString("11111111-1111-1111-1111-111111111111");
        String reservationId = UUID.randomUUID().toString();
        when(redisTemplate.opsForHash()).thenReturn(hashOperations);
        when(hashOperations.entries("reservation:" + reservationId)).thenReturn(holdOf(2));

        service().checkout(checkoutRequest(reservationId, List.of("Ana Silva", "Bruno Costa"), "PROMO10"), userId);

        ArgumentCaptor<Object> captor = ArgumentCaptor.forClass(Object.class);
        verify(checkoutProducer).sendOrderToQueue(any(), captor.capture());
        CheckoutMessageDTO message = (CheckoutMessageDTO) captor.getValue();
        assertThat(message.couponCode()).isEqualTo("PROMO10");
    }

    @Test
    void checkout_quantidadeDeNomesNaoBateComAReserva_rejeitaSemPublicar() {
        UUID userId = UUID.fromString("11111111-1111-1111-1111-111111111111");
        String reservationId = UUID.randomUUID().toString();
        when(redisTemplate.opsForHash()).thenReturn(hashOperations);
        when(hashOperations.entries("reservation:" + reservationId)).thenReturn(holdOf(2));

        assertThatThrownBy(() -> service().checkout(checkoutRequest(reservationId, List.of("Ana Silva")), userId))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("2 ingresso(s)");

        verify(checkoutProducer, never()).sendOrderToQueue(any(), any());
        verify(redisTemplate, never()).delete(any(String.class));
    }
}
