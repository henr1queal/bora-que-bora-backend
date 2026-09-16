package com.silva.henrique.core_api.web;

import com.silva.henrique.core_api.security.CurrentUser;
import com.silva.henrique.core_api.service.ReferrerService;
import com.silva.henrique.core_api.web.dto.ReferrerInput;
import com.silva.henrique.core_api.web.dto.ReferrerOutput;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/** Só a produtora dona do evento (ou ROOT) — divulgadores nunca acessam isso diretamente. */
@RestController
@RequestMapping("/events/{eventId}/referrers")
public class ReferrerController {

    private final ReferrerService referrerService;

    public ReferrerController(ReferrerService referrerService) {
        this.referrerService = referrerService;
    }

    @PostMapping
    public ResponseEntity<ReferrerOutput> create(@PathVariable UUID eventId, @Valid @RequestBody ReferrerInput input) {
        return ResponseEntity.ok(referrerService.create(eventId, CurrentUser.companyId(), input));
    }

    @GetMapping
    public ResponseEntity<List<ReferrerOutput>> list(@PathVariable UUID eventId) {
        return ResponseEntity.ok(referrerService.list(eventId, CurrentUser.companyId()));
    }

    @PatchMapping("/{referrerId}")
    public ResponseEntity<ReferrerOutput> update(@PathVariable UUID eventId, @PathVariable UUID referrerId,
                                                  @Valid @RequestBody ReferrerInput input) {
        return ResponseEntity.ok(referrerService.update(eventId, referrerId, CurrentUser.companyId(), input));
    }
}
