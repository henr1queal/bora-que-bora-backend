package com.silva.henrique.tickets_api.controller;

import com.silva.henrique.tickets_api.records.CheckoutRequestDTO;
import com.silva.henrique.tickets_api.records.ReservationRequestDTO;
import com.silva.henrique.tickets_api.records.ReservationResponseDTO;
import com.silva.henrique.tickets_api.service.ReservationService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/tickets")
public class TicketController {

    private final ReservationService reservationService;

    public TicketController(ReservationService reservationService) {
        this.reservationService = reservationService;
    }

    @PostMapping("/booking")
    public ResponseEntity<ReservationResponseDTO> reserve(@Valid @RequestBody ReservationRequestDTO request) {
        return ResponseEntity.ok(reservationService.reserve(request));
    }

    @PostMapping("/checkout")
    public ResponseEntity<String> checkout(@Valid @RequestBody CheckoutRequestDTO request) {
        reservationService.checkout(request);
        return ResponseEntity.accepted().body("Your order has been received and is being processed.");
    }
}
