package com.silva.henrique.core_api.web;

import com.silva.henrique.core_api.security.CurrentUser;
import com.silva.henrique.core_api.service.BatchService;
import com.silva.henrique.core_api.web.dto.BatchInput;
import com.silva.henrique.core_api.web.dto.BatchOutput;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
public class BatchController {

    private final BatchService batchService;

    public BatchController(BatchService batchService) {
        this.batchService = batchService;
    }

    @PostMapping("/ticket-types/{ticketTypeId}/batches")
    public ResponseEntity<BatchOutput> create(@PathVariable UUID ticketTypeId, @Valid @RequestBody BatchInput input) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(batchService.create(ticketTypeId, CurrentUser.companyId(), input));
    }

    @GetMapping("/ticket-types/{ticketTypeId}/batches")
    public ResponseEntity<List<BatchOutput>> listByTicketType(@PathVariable UUID ticketTypeId) {
        return ResponseEntity.ok(batchService.listByTicketType(ticketTypeId, CurrentUser.companyIdOrNull()));
    }

    @PutMapping("/batches/{id}")
    public ResponseEntity<BatchOutput> update(@PathVariable UUID id, @Valid @RequestBody BatchInput input) {
        return ResponseEntity.ok(batchService.update(id, CurrentUser.companyId(), input));
    }

    @PostMapping("/ticket-types/{ticketTypeId}/batches/activate-next")
    public ResponseEntity<BatchOutput> activateNext(@PathVariable UUID ticketTypeId) {
        return ResponseEntity.ok(batchService.activateNext(ticketTypeId, CurrentUser.companyId()));
    }
}
