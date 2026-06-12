package com.silva.henrique.tickets_api.controller;

import com.silva.henrique.tickets_api.records.CheckoutRequestDTO;
import com.silva.henrique.tickets_api.records.TicketBookingDTO;
import com.silva.henrique.tickets_api.service.CheckoutProducer;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;

@RestController
@RequestMapping("/tickets")
public class TicketController {

    @Autowired
    private StringRedisTemplate redisTemplate;
    @Autowired
    private CheckoutProducer checkoutProducer;

    @PostMapping("/booking")
    public ResponseEntity<String> reserve(@Valid @RequestBody TicketBookingDTO request) {
        String eventId = request.eventId();
        String seatId = request.seatId();
        String userId = request.userId();

        String lockKey = "lock:event:" + eventId + ":seat:" + seatId;

        Boolean succeededInBlock = redisTemplate.opsForValue().setIfAbsent(lockKey, userId, Duration.ofMinutes(5));

        if (Boolean.TRUE.equals(succeededInBlock)) {
            return ResponseEntity.ok("Reserved seat! You have 5 minutes to complete your buy.");
        } else  {
            return ResponseEntity.ok("Seat already reserved. Select another seat.");
        }
    }

    @PostMapping("/checkout")
    public ResponseEntity<String> checkout(@Valid @RequestBody CheckoutRequestDTO request) {
        String lockKey = "lock:event:" + request.eventId() + ":seat:" + request.seatId();

        String bookingOwner = redisTemplate.opsForValue().get(lockKey);

        if (bookingOwner == null || !bookingOwner.equals(request.userId())) {
            return ResponseEntity.status(HttpStatus.BAD_GATEWAY).body("Error: Reserve already done or invalid.");
        }

        checkoutProducer.sendOrderToQueue(request.eventId(), request);

        return ResponseEntity.accepted().body("Your order has been received and is being processed.");
    }
}
