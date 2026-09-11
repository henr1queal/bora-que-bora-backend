package com.silva.henrique.core_api.web;

import com.silva.henrique.core_api.security.CurrentUser;
import com.silva.henrique.core_api.service.TicketService;
import com.silva.henrique.core_api.web.dto.MyDoorControlEventOutput;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/me")
public class MeController {

    private final TicketService ticketService;

    public MeController(TicketService ticketService) {
        this.ticketService = ticketService;
    }

    @GetMapping("/door-control-events")
    public ResponseEntity<List<MyDoorControlEventOutput>> doorControlEvents() {
        return ResponseEntity.ok(ticketService.listMyDoorControlEvents(CurrentUser.id()));
    }
}
