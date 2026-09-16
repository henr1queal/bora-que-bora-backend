package com.silva.henrique.core_api.service;

import com.silva.henrique.core_api.domain.event.BrazilianState;
import com.silva.henrique.core_api.domain.event.Event;
import com.silva.henrique.core_api.domain.order.OrderRepository;
import com.silva.henrique.core_api.domain.referrer.Referrer;
import com.silva.henrique.core_api.domain.referrer.ReferrerRepository;
import com.silva.henrique.core_api.web.dto.ReferrerInput;
import com.silva.henrique.core_api.web.dto.ReferrerOutput;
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
class ReferrerServiceTest {

    @Mock
    private ReferrerRepository referrerRepository;

    @Mock
    private OrderRepository orderRepository;

    @Mock
    private EventService eventService;

    private ReferrerService referrerService;

    private Event eventOf(UUID id) {
        Event event = new Event(UUID.randomUUID(), "Show Teste", "<p>x</p>", BrazilianState.AL, "Maceió", "Rua X",
                Instant.now().plus(30, java.time.temporal.ChronoUnit.DAYS));
        ReflectionTestUtils.setField(event, "id", id);
        return event;
    }

    @org.junit.jupiter.api.BeforeEach
    void setUp() {
        referrerService = new ReferrerService(referrerRepository, orderRepository, eventService);
    }

    private ReferrerInput inputOf(String name, String email, BigDecimal commission, boolean active) {
        return new ReferrerInput(name, email, commission, active);
    }

    @Test
    void create_dadosValidos_criaComSucessoESemComissaoAinda() {
        UUID eventId = UUID.randomUUID();
        UUID companyId = UUID.randomUUID();
        when(eventService.findOrThrow(eventId)).thenReturn(eventOf(eventId));

        ReferrerOutput output = referrerService.create(eventId, companyId,
                inputOf("Ana Divulgadora", "ana@teste.com", BigDecimal.TEN, true));

        assertThat(output.name()).isEqualTo("Ana Divulgadora");
        assertThat(output.code()).hasSize(8);
        assertThat(output.paidOrders()).isZero();
        assertThat(output.totalCommissionAmount()).isEqualByComparingTo("0");
    }

    @Test
    void create_naoDono_negaAcesso() {
        UUID eventId = UUID.randomUUID();
        when(eventService.findOrThrow(eventId)).thenReturn(eventOf(eventId));
        doThrow(new AccessDeniedException("sem permissão")).when(eventService).requireOwnerOrRoot(any(), any());

        assertThatThrownBy(() -> referrerService.create(eventId, UUID.randomUUID(),
                inputOf("Ana", "ana@teste.com", BigDecimal.TEN, true)))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void list_calculaComissaoSobreOSubtotalPagoComOPercentualAtual() {
        UUID eventId = UUID.randomUUID();
        UUID companyId = UUID.randomUUID();
        when(eventService.findOrThrow(eventId)).thenReturn(eventOf(eventId));

        Referrer referrer = new Referrer(eventId, "Ana", "ana@teste.com", BigDecimal.TEN);
        ReflectionTestUtils.setField(referrer, "id", UUID.randomUUID());
        when(referrerRepository.findByEventIdOrderByCreatedAtDesc(eventId)).thenReturn(List.of(referrer));

        OrderRepository.ReferrerStatsRow row = new OrderRepository.ReferrerStatsRow() {
            public UUID getReferrerId() {
                return referrer.getId();
            }

            public Long getOrderCount() {
                return 3L;
            }

            public BigDecimal getSubtotalSum() {
                return BigDecimal.valueOf(300);
            }
        };
        when(orderRepository.aggregateReferrerStatsByEventId(eventId)).thenReturn(List.of(row));

        List<ReferrerOutput> result = referrerService.list(eventId, companyId);

        assertThat(result).hasSize(1);
        assertThat(result.get(0).paidOrders()).isEqualTo(3);
        assertThat(result.get(0).totalCommissionAmount()).isEqualByComparingTo("30.00");
    }

    @Test
    void list_semPedidosPagosAinda_comissaoZerada() {
        UUID eventId = UUID.randomUUID();
        UUID companyId = UUID.randomUUID();
        when(eventService.findOrThrow(eventId)).thenReturn(eventOf(eventId));

        Referrer referrer = new Referrer(eventId, "Ana", "ana@teste.com", BigDecimal.TEN);
        ReflectionTestUtils.setField(referrer, "id", UUID.randomUUID());
        when(referrerRepository.findByEventIdOrderByCreatedAtDesc(eventId)).thenReturn(List.of(referrer));
        when(orderRepository.aggregateReferrerStatsByEventId(eventId)).thenReturn(List.of());

        List<ReferrerOutput> result = referrerService.list(eventId, companyId);

        assertThat(result.get(0).paidOrders()).isZero();
        assertThat(result.get(0).totalCommissionAmount()).isEqualByComparingTo("0");
    }

    @Test
    void update_referrerDeOutroEvento_retorna404() {
        UUID eventId = UUID.randomUUID();
        UUID companyId = UUID.randomUUID();
        when(eventService.findOrThrow(eventId)).thenReturn(eventOf(eventId));

        Referrer fromOtherEvent = new Referrer(UUID.randomUUID(), "Ana", "ana@teste.com", BigDecimal.TEN);
        UUID referrerId = UUID.randomUUID();
        ReflectionTestUtils.setField(fromOtherEvent, "id", referrerId);
        when(referrerRepository.findById(referrerId)).thenReturn(Optional.of(fromOtherEvent));

        assertThatThrownBy(() -> referrerService.update(eventId, referrerId, companyId,
                inputOf("Ana", "ana@teste.com", BigDecimal.TEN, true)))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("não encontrado");
    }

    @Test
    void update_dadosValidos_atualizaCampos() {
        UUID eventId = UUID.randomUUID();
        UUID companyId = UUID.randomUUID();
        when(eventService.findOrThrow(eventId)).thenReturn(eventOf(eventId));

        Referrer referrer = new Referrer(eventId, "Ana", "ana@teste.com", BigDecimal.TEN);
        UUID referrerId = UUID.randomUUID();
        ReflectionTestUtils.setField(referrer, "id", referrerId);
        when(referrerRepository.findById(referrerId)).thenReturn(Optional.of(referrer));
        when(orderRepository.aggregateReferrerStatsByEventId(eventId)).thenReturn(List.of());

        ReferrerOutput output = referrerService.update(eventId, referrerId, companyId,
                inputOf("Ana Nova", "ananova@teste.com", BigDecimal.valueOf(20), false));

        assertThat(output.name()).isEqualTo("Ana Nova");
        assertThat(output.email()).isEqualTo("ananova@teste.com");
        assertThat(output.commissionPercentage()).isEqualByComparingTo("20");
        assertThat(output.active()).isFalse();
    }
}
