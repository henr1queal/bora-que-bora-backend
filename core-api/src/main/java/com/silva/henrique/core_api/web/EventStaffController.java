package com.silva.henrique.core_api.web;

import com.silva.henrique.core_api.security.CurrentUser;
import com.silva.henrique.core_api.service.EventStaffService;
import com.silva.henrique.core_api.web.dto.EventStaffInput;
import com.silva.henrique.core_api.web.dto.EventStaffOutput;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/events/{eventId}/staff")
public class EventStaffController {

    private final EventStaffService eventStaffService;

    public EventStaffController(EventStaffService eventStaffService) {
        this.eventStaffService = eventStaffService;
    }

    @PostMapping
    public ResponseEntity<EventStaffOutput> assign(@PathVariable UUID eventId, @Valid @RequestBody EventStaffInput input) {
        return ResponseEntity.status(HttpStatus.CREATED).body(eventStaffService.assign(eventId, CurrentUser.id(), input));
    }

    @GetMapping
    public ResponseEntity<List<EventStaffOutput>> list(@PathVariable UUID eventId) {
        return ResponseEntity.ok(eventStaffService.list(eventId, CurrentUser.id()));
    }

    @DeleteMapping("/{assignmentId}")
    public ResponseEntity<Void> remove(@PathVariable UUID eventId, @PathVariable UUID assignmentId) {
        eventStaffService.remove(eventId, assignmentId, CurrentUser.id());
        return ResponseEntity.noContent().build();
    }
}
