package com.silva.henrique.core_api.web;

import com.silva.henrique.core_api.security.CurrentUser;
import com.silva.henrique.core_api.service.TicketTypeService;
import com.silva.henrique.core_api.web.dto.TicketTypeInput;
import com.silva.henrique.core_api.web.dto.TicketTypeOutput;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
public class TicketTypeController {

    private final TicketTypeService ticketTypeService;

    public TicketTypeController(TicketTypeService ticketTypeService) {
        this.ticketTypeService = ticketTypeService;
    }

    @PostMapping("/events/{eventId}/ticket-types")
    public ResponseEntity<TicketTypeOutput> create(@PathVariable UUID eventId, @Valid @RequestBody TicketTypeInput input) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ticketTypeService.create(eventId, CurrentUser.companyId(), input));
    }

    @GetMapping("/events/{eventId}/ticket-types")
    public ResponseEntity<List<TicketTypeOutput>> listByEvent(@PathVariable UUID eventId) {
        return ResponseEntity.ok(ticketTypeService.listByEvent(eventId, CurrentUser.companyIdOrNull()));
    }

    @PutMapping("/ticket-types/{id}")
    public ResponseEntity<TicketTypeOutput> update(@PathVariable UUID id, @Valid @RequestBody TicketTypeInput input) {
        return ResponseEntity.ok(ticketTypeService.update(id, CurrentUser.companyId(), input));
    }

    @PostMapping("/ticket-types/{id}/publish")
    public ResponseEntity<TicketTypeOutput> publish(@PathVariable UUID id) {
        return ResponseEntity.ok(ticketTypeService.publish(id, CurrentUser.companyId()));
    }
}
