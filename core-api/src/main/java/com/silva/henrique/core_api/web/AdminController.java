package com.silva.henrique.core_api.web;

import com.silva.henrique.core_api.domain.event.EventStatus;
import com.silva.henrique.core_api.service.EventService;
import com.silva.henrique.core_api.service.OrderService;
import com.silva.henrique.core_api.service.UserAdminService;
import com.silva.henrique.core_api.web.dto.EventOutput;
import com.silva.henrique.core_api.web.dto.PlatformStatsOutput;
import com.silva.henrique.core_api.web.dto.RejectEventInput;
import com.silva.henrique.core_api.web.dto.UserAdminOutput;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/** Tudo aqui é restrito a ROOT — a checagem acontece dentro dos services (CurrentUser.requireRoot()). */
@RestController
@RequestMapping("/admin")
public class AdminController {

    private final EventService eventService;
    private final UserAdminService userAdminService;
    private final OrderService orderService;

    public AdminController(EventService eventService, UserAdminService userAdminService, OrderService orderService) {
        this.eventService = eventService;
        this.userAdminService = userAdminService;
        this.orderService = orderService;
    }

    @GetMapping("/events/pending")
    public ResponseEntity<Page<EventOutput>> pendingEvents(@PageableDefault(size = 20) Pageable pageable) {
        return ResponseEntity.ok(eventService.listPendingReview(pageable));
    }

    @PostMapping("/events/{id}/approve")
    public ResponseEntity<EventOutput> approveEvent(@PathVariable UUID id) {
        return ResponseEntity.ok(eventService.approve(id));
    }

    @PostMapping("/events/{id}/reject")
    public ResponseEntity<EventOutput> rejectEvent(@PathVariable UUID id, @Valid @RequestBody RejectEventInput input) {
        return ResponseEntity.ok(eventService.reject(id, input.reason()));
    }

    @GetMapping("/events")
    public ResponseEntity<Page<EventOutput>> events(@RequestParam(required = false) EventStatus status,
                                                       @RequestParam(required = false) String query,
                                                       @PageableDefault(size = 20) Pageable pageable) {
        return ResponseEntity.ok(eventService.searchAsAdmin(status, query, pageable));
    }

    @GetMapping("/users")
    public ResponseEntity<Page<UserAdminOutput>> users(@RequestParam(required = false) String query,
                                                         @PageableDefault(size = 20) Pageable pageable) {
        return ResponseEntity.ok(userAdminService.list(query, pageable));
    }

    @PostMapping("/users/{id}/ban")
    public ResponseEntity<Void> banUser(@PathVariable UUID id) {
        userAdminService.ban(id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/users/{id}/unban")
    public ResponseEntity<Void> unbanUser(@PathVariable UUID id) {
        userAdminService.unban(id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/platform-stats")
    public ResponseEntity<PlatformStatsOutput> platformStats() {
        return ResponseEntity.ok(orderService.getPlatformStats());
    }
}
