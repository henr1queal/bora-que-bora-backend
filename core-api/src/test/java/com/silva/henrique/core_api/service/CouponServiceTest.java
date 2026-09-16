package com.silva.henrique.core_api.service;

import com.silva.henrique.core_api.domain.coupon.Coupon;
import com.silva.henrique.core_api.domain.coupon.CouponRepository;
import com.silva.henrique.core_api.domain.coupon.DiscountType;
import com.silva.henrique.core_api.domain.event.BrazilianState;
import com.silva.henrique.core_api.domain.event.Event;
import com.silva.henrique.core_api.web.dto.CouponInput;
import com.silva.henrique.core_api.web.dto.CouponOutput;
import com.silva.henrique.core_api.web.dto.CouponValidationOutput;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CouponServiceTest {

    @Mock
    private CouponRepository couponRepository;

    @Mock
    private EventService eventService;

    private CouponService couponService;

    private Event eventOf(UUID id) {
        Event event = new Event(UUID.randomUUID(), "Show Teste", "<p>x</p>", BrazilianState.AL, "Maceió", "Rua X",
                Instant.now().plus(30, java.time.temporal.ChronoUnit.DAYS));
        ReflectionTestUtils.setField(event, "id", id);
        return event;
    }

    @org.junit.jupiter.api.BeforeEach
    void setUp() {
        couponService = new CouponService(couponRepository, eventService);
    }

    private CouponInput inputOf(String code, DiscountType type, BigDecimal value, Integer maxUses) {
        return new CouponInput(code, type, value, maxUses, true);
    }

    @Test
    void create_codigoNovo_criaComSucesso() {
        UUID eventId = UUID.randomUUID();
        UUID companyId = UUID.randomUUID();
        when(eventService.findOrThrow(eventId)).thenReturn(eventOf(eventId));
        when(couponRepository.findByEventIdAndCodeIgnoreCase(eventId, "PROMO10")).thenReturn(Optional.empty());

        CouponOutput output = couponService.create(eventId, companyId, inputOf("PROMO10", DiscountType.PERCENTAGE,
                BigDecimal.TEN, 100));

        assertThat(output.code()).isEqualTo("PROMO10");
        assertThat(output.discountType()).isEqualTo(DiscountType.PERCENTAGE);
    }

    @Test
    void create_codigoJaExisteNoEvento_rejeitaComConflito() {
        UUID eventId = UUID.randomUUID();
        UUID companyId = UUID.randomUUID();
        when(eventService.findOrThrow(eventId)).thenReturn(eventOf(eventId));
        Coupon existing = new Coupon(eventId, "PROMO10", DiscountType.PERCENTAGE, BigDecimal.TEN, null);
        when(couponRepository.findByEventIdAndCodeIgnoreCase(eventId, "PROMO10")).thenReturn(Optional.of(existing));

        assertThatThrownBy(() -> couponService.create(eventId, companyId,
                inputOf("PROMO10", DiscountType.PERCENTAGE, BigDecimal.TEN, null)))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("existe um cupom");
    }

    @Test
    void create_percentualAcimaDe100_rejeitaCom400() {
        UUID eventId = UUID.randomUUID();
        UUID companyId = UUID.randomUUID();
        when(eventService.findOrThrow(eventId)).thenReturn(eventOf(eventId));

        assertThatThrownBy(() -> couponService.create(eventId, companyId,
                inputOf("PROMO", DiscountType.PERCENTAGE, BigDecimal.valueOf(150), null)))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("100%");
    }

    @Test
    void create_valorFixoAcimaDe100PodeExistir_naoRejeita() {
        UUID eventId = UUID.randomUUID();
        UUID companyId = UUID.randomUUID();
        when(eventService.findOrThrow(eventId)).thenReturn(eventOf(eventId));
        when(couponRepository.findByEventIdAndCodeIgnoreCase(any(), any())).thenReturn(Optional.empty());

        CouponOutput output = couponService.create(eventId, companyId,
                inputOf("PROMO", DiscountType.FIXED, BigDecimal.valueOf(150), null));

        assertThat(output.discountValue()).isEqualByComparingTo("150");
    }

    @Test
    void create_naoDono_negaAcesso() {
        UUID eventId = UUID.randomUUID();
        when(eventService.findOrThrow(eventId)).thenReturn(eventOf(eventId));
        doThrow(new AccessDeniedException("sem permissão")).when(eventService).requireOwnerOrRoot(any(), any());

        assertThatThrownBy(() -> couponService.create(eventId, UUID.randomUUID(),
                inputOf("PROMO", DiscountType.PERCENTAGE, BigDecimal.TEN, null)))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void update_trocaCodigoParaUmJaUsadoPorOutroCupom_rejeitaComConflito() {
        UUID eventId = UUID.randomUUID();
        UUID companyId = UUID.randomUUID();
        when(eventService.findOrThrow(eventId)).thenReturn(eventOf(eventId));

        Coupon toUpdate = new Coupon(eventId, "OLD", DiscountType.PERCENTAGE, BigDecimal.TEN, null);
        ReflectionTestUtils.setField(toUpdate, "id", UUID.randomUUID());
        when(couponRepository.findById(toUpdate.getId())).thenReturn(Optional.of(toUpdate));

        Coupon other = new Coupon(eventId, "NEW", DiscountType.PERCENTAGE, BigDecimal.TEN, null);
        ReflectionTestUtils.setField(other, "id", UUID.randomUUID());
        when(couponRepository.findByEventIdAndCodeIgnoreCase(eventId, "NEW")).thenReturn(Optional.of(other));

        assertThatThrownBy(() -> couponService.update(eventId, toUpdate.getId(), companyId,
                inputOf("NEW", DiscountType.PERCENTAGE, BigDecimal.TEN, null)))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("existe um cupom");
    }

    @Test
    void update_cupomDeOutroEvento_retorna404() {
        UUID eventId = UUID.randomUUID();
        UUID companyId = UUID.randomUUID();
        when(eventService.findOrThrow(eventId)).thenReturn(eventOf(eventId));

        Coupon fromOtherEvent = new Coupon(UUID.randomUUID(), "X", DiscountType.PERCENTAGE, BigDecimal.TEN, null);
        UUID couponId = UUID.randomUUID();
        ReflectionTestUtils.setField(fromOtherEvent, "id", couponId);
        when(couponRepository.findById(couponId)).thenReturn(Optional.of(fromOtherEvent));

        assertThatThrownBy(() -> couponService.update(eventId, couponId, companyId,
                inputOf("X", DiscountType.PERCENTAGE, BigDecimal.TEN, null)))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("não encontrado");
    }

    @Test
    void list_delegaAoRepositorioEExigeDono() {
        UUID eventId = UUID.randomUUID();
        UUID companyId = UUID.randomUUID();
        when(eventService.findOrThrow(eventId)).thenReturn(eventOf(eventId));
        when(couponRepository.findByEventIdOrderByCreatedAtDesc(eventId)).thenReturn(List.of());

        List<CouponOutput> result = couponService.list(eventId, companyId);

        assertThat(result).isEmpty();
    }

    @Test
    void validate_cupomInexistente_retornaInvalido() {
        UUID eventId = UUID.randomUUID();
        when(couponRepository.findByEventIdAndCodeIgnoreCase(eventId, "NADA")).thenReturn(Optional.empty());

        CouponValidationOutput result = couponService.validate(eventId, "NADA");

        assertThat(result.valid()).isFalse();
    }

    @Test
    void validate_cupomInativo_retornaInvalido() {
        UUID eventId = UUID.randomUUID();
        Coupon coupon = new Coupon(eventId, "X", DiscountType.PERCENTAGE, BigDecimal.TEN, null);
        coupon.setActive(false);
        when(couponRepository.findByEventIdAndCodeIgnoreCase(eventId, "X")).thenReturn(Optional.of(coupon));

        assertThat(couponService.validate(eventId, "X").valid()).isFalse();
    }

    @Test
    void validate_cupomComLimiteDeUsosAtingido_retornaInvalido() {
        UUID eventId = UUID.randomUUID();
        Coupon coupon = new Coupon(eventId, "X", DiscountType.PERCENTAGE, BigDecimal.TEN, 5);
        coupon.setUsesCount(5);
        when(couponRepository.findByEventIdAndCodeIgnoreCase(eventId, "X")).thenReturn(Optional.of(coupon));

        assertThat(couponService.validate(eventId, "X").valid()).isFalse();
    }

    @Test
    void validate_cupomValido_retornaDescontoParaPreview() {
        UUID eventId = UUID.randomUUID();
        Coupon coupon = new Coupon(eventId, "X", DiscountType.FIXED, BigDecimal.valueOf(15), null);
        when(couponRepository.findByEventIdAndCodeIgnoreCase(eventId, "X")).thenReturn(Optional.of(coupon));

        CouponValidationOutput result = couponService.validate(eventId, "X");

        assertThat(result.valid()).isTrue();
        assertThat(result.discountType()).isEqualTo(DiscountType.FIXED);
        assertThat(result.discountValue()).isEqualByComparingTo("15");
    }
}
