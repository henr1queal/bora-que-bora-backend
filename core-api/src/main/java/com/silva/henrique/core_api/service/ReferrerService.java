package com.silva.henrique.core_api.service;

import com.silva.henrique.core_api.domain.event.Event;
import com.silva.henrique.core_api.domain.order.OrderRepository;
import com.silva.henrique.core_api.domain.referrer.Referrer;
import com.silva.henrique.core_api.domain.referrer.ReferrerRepository;
import com.silva.henrique.core_api.web.dto.ReferrerInput;
import com.silva.henrique.core_api.web.dto.ReferrerOutput;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

import static org.springframework.http.HttpStatus.NOT_FOUND;

/**
 * Divulgadores — sem repasse automático (não existe walletId de divulgador ainda). O relatório de
 * comissão aqui é só informativo, pra reconciliação manual da produtora; o percentual usado é
 * sempre o ATUAL do divulgador, não um snapshot de quando cada pedido foi pago.
 */
@Service
public class ReferrerService {

    private final ReferrerRepository referrerRepository;
    private final OrderRepository orderRepository;
    private final EventService eventService;

    public ReferrerService(ReferrerRepository referrerRepository, OrderRepository orderRepository,
                            EventService eventService) {
        this.referrerRepository = referrerRepository;
        this.orderRepository = orderRepository;
        this.eventService = eventService;
    }

    @Transactional
    public ReferrerOutput create(UUID eventId, UUID currentUserCompanyId, ReferrerInput input) {
        Event event = eventService.findOrThrow(eventId);
        eventService.requireOwnerOrRoot(event, currentUserCompanyId);

        Referrer referrer = new Referrer(eventId, input.name(), input.email(), input.commissionPercentage());
        referrer.setActive(input.active());
        referrerRepository.save(referrer);
        return toOutput(referrer, 0, BigDecimal.ZERO);
    }

    @Transactional
    public ReferrerOutput update(UUID eventId, UUID referrerId, UUID currentUserCompanyId, ReferrerInput input) {
        Event event = eventService.findOrThrow(eventId);
        eventService.requireOwnerOrRoot(event, currentUserCompanyId);

        Referrer referrer = findOwnedOrThrow(eventId, referrerId);
        referrer.setName(input.name());
        referrer.setEmail(input.email());
        referrer.setCommissionPercentage(input.commissionPercentage());
        referrer.setActive(input.active());

        Map<UUID, OrderRepository.ReferrerStatsRow> stats = statsByReferrerId(eventId);
        return toOutputWithStats(referrer, stats);
    }

    public List<ReferrerOutput> list(UUID eventId, UUID currentUserCompanyId) {
        Event event = eventService.findOrThrow(eventId);
        eventService.requireOwnerOrRoot(event, currentUserCompanyId);

        Map<UUID, OrderRepository.ReferrerStatsRow> stats = statsByReferrerId(eventId);
        return referrerRepository.findByEventIdOrderByCreatedAtDesc(eventId).stream()
                .map(referrer -> toOutputWithStats(referrer, stats))
                .toList();
    }

    private Map<UUID, OrderRepository.ReferrerStatsRow> statsByReferrerId(UUID eventId) {
        return orderRepository.aggregateReferrerStatsByEventId(eventId).stream()
                .collect(Collectors.toMap(OrderRepository.ReferrerStatsRow::getReferrerId, row -> row));
    }

    private ReferrerOutput toOutputWithStats(Referrer referrer, Map<UUID, OrderRepository.ReferrerStatsRow> stats) {
        OrderRepository.ReferrerStatsRow row = stats.get(referrer.getId());
        long paidOrders = row != null ? row.getOrderCount() : 0;
        BigDecimal subtotalSum = row != null ? row.getSubtotalSum() : BigDecimal.ZERO;
        BigDecimal commission = subtotalSum.multiply(referrer.getCommissionPercentage())
                .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
        return toOutput(referrer, paidOrders, commission);
    }

    private Referrer findOwnedOrThrow(UUID eventId, UUID referrerId) {
        Referrer referrer = referrerRepository.findById(referrerId)
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Divulgador não encontrado."));
        if (!referrer.getEventId().equals(eventId)) {
            throw new ResponseStatusException(NOT_FOUND, "Divulgador não encontrado.");
        }
        return referrer;
    }

    private ReferrerOutput toOutput(Referrer referrer, long paidOrders, BigDecimal totalCommissionAmount) {
        return new ReferrerOutput(referrer.getId(), referrer.getEventId(), referrer.getName(), referrer.getEmail(),
                referrer.getCommissionPercentage(), referrer.getCode(), referrer.isActive(), paidOrders,
                totalCommissionAmount);
    }
}
