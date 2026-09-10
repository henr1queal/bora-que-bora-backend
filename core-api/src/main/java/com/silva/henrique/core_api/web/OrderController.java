package com.silva.henrique.core_api.web;

import com.silva.henrique.core_api.security.CurrentUser;
import com.silva.henrique.core_api.service.OrderService;
import com.silva.henrique.core_api.service.TicketService;
import com.silva.henrique.core_api.web.dto.OrderOutput;
import com.silva.henrique.core_api.web.dto.TicketOutput;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/orders")
public class OrderController {

    private final OrderService orderService;
    private final TicketService ticketService;

    public OrderController(OrderService orderService, TicketService ticketService) {
        this.orderService = orderService;
        this.ticketService = ticketService;
    }

    @GetMapping("/me")
    public ResponseEntity<Page<OrderOutput>> mine(@PageableDefault(size = 20) Pageable pageable) {
        return ResponseEntity.ok(orderService.listMine(CurrentUser.id(), pageable));
    }

    @PostMapping("/{id}/refund-request")
    public ResponseEntity<Void> requestRefund(@PathVariable UUID id) {
        orderService.requestRefund(id, CurrentUser.id());
        return ResponseEntity.accepted().build();
    }

    @GetMapping("/{id}/tickets")
    public ResponseEntity<List<TicketOutput>> tickets(@PathVariable UUID id) {
        return ResponseEntity.ok(ticketService.listForOrder(id, CurrentUser.id()));
    }
}
