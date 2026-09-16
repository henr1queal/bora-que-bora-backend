package com.silva.henrique.core_api.web;

import com.silva.henrique.core_api.security.CurrentUser;
import com.silva.henrique.core_api.service.CouponService;
import com.silva.henrique.core_api.web.dto.CouponInput;
import com.silva.henrique.core_api.web.dto.CouponOutput;
import com.silva.henrique.core_api.web.dto.CouponValidationOutput;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/events/{eventId}/coupons")
public class CouponController {

    private final CouponService couponService;

    public CouponController(CouponService couponService) {
        this.couponService = couponService;
    }

    @PostMapping
    public ResponseEntity<CouponOutput> create(@PathVariable UUID eventId, @Valid @RequestBody CouponInput input) {
        return ResponseEntity.ok(couponService.create(eventId, CurrentUser.companyId(), input));
    }

    @GetMapping
    public ResponseEntity<List<CouponOutput>> list(@PathVariable UUID eventId) {
        return ResponseEntity.ok(couponService.list(eventId, CurrentUser.companyId()));
    }

    @PatchMapping("/{couponId}")
    public ResponseEntity<CouponOutput> update(@PathVariable UUID eventId, @PathVariable UUID couponId,
                                                @Valid @RequestBody CouponInput input) {
        return ResponseEntity.ok(couponService.update(eventId, couponId, CurrentUser.companyId(), input));
    }

    /** Qualquer usuário autenticado (é o comprador, no checkout, pré-visualizando o desconto). */
    @GetMapping("/validate")
    public ResponseEntity<CouponValidationOutput> validate(@PathVariable UUID eventId, @RequestParam String code) {
        return ResponseEntity.ok(couponService.validate(eventId, code));
    }
}
