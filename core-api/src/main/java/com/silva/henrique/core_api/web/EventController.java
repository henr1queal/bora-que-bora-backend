package com.silva.henrique.core_api.web;

import com.silva.henrique.core_api.domain.event.BrazilianState;
import com.silva.henrique.core_api.security.CurrentUser;
import com.silva.henrique.core_api.service.BatchService;
import com.silva.henrique.core_api.service.EventService;
import com.silva.henrique.core_api.service.OrderService;
import com.silva.henrique.core_api.service.TicketService;
import com.silva.henrique.core_api.web.dto.DoorControlTicketOutput;
import com.silva.henrique.core_api.web.dto.EventInput;
import com.silva.henrique.core_api.web.dto.EventOutput;
import com.silva.henrique.core_api.web.dto.EventStatsOutput;
import com.silva.henrique.core_api.web.dto.MyDoorControlEventOutput;
import com.silva.henrique.core_api.web.dto.OrderOutput;
import com.silva.henrique.core_api.web.dto.TicketCheckinHistoryOutput;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/events")
public class EventController {

    private final EventService eventService;
    private final OrderService orderService;
    private final TicketService ticketService;
    private final BatchService batchService;

    public EventController(EventService eventService, OrderService orderService, TicketService ticketService,
                            BatchService batchService) {
        this.eventService = eventService;
        this.orderService = orderService;
        this.ticketService = ticketService;
        this.batchService = batchService;
    }

    @PostMapping
    public ResponseEntity<EventOutput> create(@Valid @RequestBody EventInput input) {
        return ResponseEntity.status(HttpStatus.CREATED).body(eventService.create(CurrentUser.companyId(), input));
    }

    @GetMapping
    public ResponseEntity<Page<EventOutput>> list(@RequestParam(required = false) UUID companyId,
                                                    @RequestParam(required = false) BrazilianState state,
                                                    @RequestParam(required = false) String q,
                                                    @PageableDefault(size = 20) Pageable pageable) {
        return ResponseEntity.ok(eventService.list(companyId, CurrentUser.companyIdOrNull(), state, q, pageable));
    }

    @GetMapping("/{id}")
    public ResponseEntity<EventOutput> getById(@PathVariable UUID id) {
        return ResponseEntity.ok(eventService.getById(id, CurrentUser.companyIdOrNull()));
    }

    @PutMapping("/{id}")
    public ResponseEntity<EventOutput> update(@PathVariable UUID id, @Valid @RequestBody EventInput input) {
        return ResponseEntity.ok(eventService.update(id, CurrentUser.companyId(), input));
    }

    @PostMapping("/{id}/publish")
    public ResponseEntity<EventOutput> publish(@PathVariable UUID id) {
        return ResponseEntity.ok(eventService.publish(id, CurrentUser.companyId()));
    }

    @PostMapping("/{id}/cancel")
    public ResponseEntity<EventOutput> cancel(@PathVariable UUID id) {
        return ResponseEntity.ok(eventService.cancel(id, CurrentUser.companyId()));
    }

    /** Dono OU ROOT — controla quando a portaria pode validar ingresso deste evento. */
    @PostMapping("/{id}/gates/open")
    public ResponseEntity<EventOutput> openGates(@PathVariable UUID id) {
        return ResponseEntity.ok(eventService.openGates(id, CurrentUser.companyId()));
    }

    @PostMapping("/{id}/gates/close")
    public ResponseEntity<EventOutput> closeGates(@PathVariable UUID id) {
        return ResponseEntity.ok(eventService.closeGates(id, CurrentUser.companyId()));
    }

    /** Dono OU ROOT — encerra o evento manualmente (fecha o portão junto). Idempotente. */
    @PostMapping("/{id}/end")
    public ResponseEntity<EventOutput> end(@PathVariable UUID id) {
        return ResponseEntity.ok(eventService.end(id, CurrentUser.companyId()));
    }

    /** Dono OU ROOT — encerra a venda de ingressos antes da hora, sem esperar o evento começar. */
    @PostMapping("/{id}/close-sales")
    public ResponseEntity<Void> closeSales(@PathVariable UUID id) {
        batchService.closeSales(id, CurrentUser.companyId());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/image")
    public ResponseEntity<EventOutput> uploadImage(@PathVariable UUID id, @RequestParam("file") MultipartFile file) {
        return ResponseEntity.ok(eventService.uploadImage(id, CurrentUser.companyId(), file));
    }

    @GetMapping("/{id}/orders")
    public ResponseEntity<Page<OrderOutput>> orders(@PathVariable UUID id, @PageableDefault(size = 20) Pageable pageable) {
        return ResponseEntity.ok(orderService.listByEvent(id, CurrentUser.companyId(), pageable));
    }

    @GetMapping("/{id}/stats")
    public ResponseEntity<EventStatsOutput> stats(@PathVariable UUID id) {
        return ResponseEntity.ok(orderService.getStats(id, CurrentUser.companyId()));
    }

    @GetMapping("/{id}/door-control")
    public ResponseEntity<List<DoorControlTicketOutput>> doorControl(@PathVariable UUID id,
                                                                        @RequestParam(required = false) String q) {
        return ResponseEntity.ok(ticketService.listForDoorControl(id, CurrentUser.id(), q));
    }

    @GetMapping("/{id}/checkin-history")
    public ResponseEntity<List<TicketCheckinHistoryOutput>> checkinHistory(@PathVariable UUID id,
                                                                            @RequestParam(required = false) String q) {
        return ResponseEntity.ok(ticketService.listCheckinHistory(id, CurrentUser.id(), q));
    }

    /** Eventos em que o usuário logado pode fazer controle de portaria — dono ou equipe atribuída. */
    @GetMapping("/me/door-control-events")
    public ResponseEntity<List<MyDoorControlEventOutput>> myDoorControlEvents() {
        return ResponseEntity.ok(ticketService.listMyDoorControlEvents(CurrentUser.id()));
    }
}
