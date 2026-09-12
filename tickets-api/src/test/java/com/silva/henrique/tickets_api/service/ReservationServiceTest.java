package com.silva.henrique.tickets_api.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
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

    private ReservationService service() {
        return new ReservationService(redisTemplate, reserveScript, releaseExpiredReservationScript,
                releaseStockScript, checkoutProducer, 5L);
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
}
