package com.silva.henrique.core_api.service;

import com.silva.henrique.core_api.domain.coupon.Coupon;
import com.silva.henrique.core_api.domain.coupon.CouponRepository;
import com.silva.henrique.core_api.domain.coupon.DiscountType;
import com.silva.henrique.core_api.domain.event.Event;
import com.silva.henrique.core_api.web.dto.CouponInput;
import com.silva.henrique.core_api.web.dto.CouponOutput;
import com.silva.henrique.core_api.web.dto.CouponValidationOutput;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static org.springframework.http.HttpStatus.CONFLICT;
import static org.springframework.http.HttpStatus.NOT_FOUND;

@Service
public class CouponService {

    private final CouponRepository couponRepository;
    private final EventService eventService;

    public CouponService(CouponRepository couponRepository, EventService eventService) {
        this.couponRepository = couponRepository;
        this.eventService = eventService;
    }

    @Transactional
    public CouponOutput create(UUID eventId, UUID currentUserCompanyId, CouponInput input) {
        Event event = eventService.findOrThrow(eventId);
        eventService.requireOwnerOrRoot(event, currentUserCompanyId);
        requireValidDiscount(input.discountType(), input.discountValue());

        if (couponRepository.findByEventIdAndCodeIgnoreCase(eventId, input.code()).isPresent()) {
            throw new ResponseStatusException(CONFLICT, "Já existe um cupom com este código para este evento.");
        }

        Coupon coupon = new Coupon(eventId, input.code(), input.discountType(), input.discountValue(), input.maxUses());
        coupon.setActive(input.active());
        couponRepository.save(coupon);
        return toOutput(coupon);
    }

    @Transactional
    public CouponOutput update(UUID eventId, UUID couponId, UUID currentUserCompanyId, CouponInput input) {
        Event event = eventService.findOrThrow(eventId);
        eventService.requireOwnerOrRoot(event, currentUserCompanyId);
        requireValidDiscount(input.discountType(), input.discountValue());

        Coupon coupon = findOwnedOrThrow(eventId, couponId);
        couponRepository.findByEventIdAndCodeIgnoreCase(eventId, input.code())
                .filter(existing -> !existing.getId().equals(couponId))
                .ifPresent(existing -> {
                    throw new ResponseStatusException(CONFLICT, "Já existe um cupom com este código para este evento.");
                });

        coupon.setCode(input.code().toUpperCase());
        coupon.setDiscountType(input.discountType());
        coupon.setDiscountValue(input.discountValue());
        coupon.setMaxUses(input.maxUses());
        coupon.setActive(input.active());
        return toOutput(coupon);
    }

    public List<CouponOutput> list(UUID eventId, UUID currentUserCompanyId) {
        Event event = eventService.findOrThrow(eventId);
        eventService.requireOwnerOrRoot(event, currentUserCompanyId);
        return couponRepository.findByEventIdOrderByCreatedAtDesc(eventId).stream().map(this::toOutput).toList();
    }

    /**
     * Chamado pelo checkout (qualquer usuário autenticado, não só o dono do evento) pra pré-visualizar
     * o desconto antes de confirmar a compra — não altera usesCount, isso só acontece de verdade no
     * worker-bookings (que também escreve na mesma tabela, mesmo padrão já usado pra "batches").
     */
    public CouponValidationOutput validate(UUID eventId, String code) {
        Coupon coupon = couponRepository.findByEventIdAndCodeIgnoreCase(eventId, code).orElse(null);
        if (coupon == null) {
            return new CouponValidationOutput(false, "Cupom não encontrado.", null, null);
        }
        if (!coupon.isActive()) {
            return new CouponValidationOutput(false, "Este cupom não está mais ativo.", null, null);
        }
        if (coupon.getMaxUses() != null && coupon.getUsesCount() >= coupon.getMaxUses()) {
            return new CouponValidationOutput(false, "Este cupom já atingiu o limite de usos.", null, null);
        }
        return new CouponValidationOutput(true, "Cupom válido.", coupon.getDiscountType(), coupon.getDiscountValue());
    }

    private Coupon findOwnedOrThrow(UUID eventId, UUID couponId) {
        Coupon coupon = couponRepository.findById(couponId)
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Cupom não encontrado."));
        if (!coupon.getEventId().equals(eventId)) {
            throw new ResponseStatusException(NOT_FOUND, "Cupom não encontrado.");
        }
        return coupon;
    }

    private void requireValidDiscount(DiscountType type, BigDecimal value) {
        if (type == DiscountType.PERCENTAGE && value.compareTo(BigDecimal.valueOf(100)) > 0) {
            throw new ResponseStatusException(BAD_REQUEST, "Desconto percentual não pode passar de 100%.");
        }
    }

    private CouponOutput toOutput(Coupon coupon) {
        return new CouponOutput(coupon.getId(), coupon.getEventId(), coupon.getCode(), coupon.getDiscountType(),
                coupon.getDiscountValue(), coupon.getMaxUses(), coupon.getUsesCount(), coupon.isActive());
    }
}
