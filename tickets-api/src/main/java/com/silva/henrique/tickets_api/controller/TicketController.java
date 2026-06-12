package com.silva.henrique.tickets_api.controller;

import com.silva.henrique.tickets_api.records.TicketBookingDTO;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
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
}
