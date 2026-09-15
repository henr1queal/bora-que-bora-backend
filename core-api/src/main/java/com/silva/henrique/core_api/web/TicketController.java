package com.silva.henrique.core_api.web;

import com.silva.henrique.core_api.security.CurrentUser;
import com.silva.henrique.core_api.service.TicketService;
import com.silva.henrique.core_api.web.dto.CheckinInput;
import com.silva.henrique.core_api.web.dto.TicketLookupOutput;
import com.silva.henrique.core_api.web.dto.TicketOutput;
import com.silva.henrique.core_api.web.dto.UpdateTicketHolderNameInput;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/tickets")
public class TicketController {

    private final TicketService ticketService;

    public TicketController(TicketService ticketService) {
        this.ticketService = ticketService;
    }

    /**
     * Só consulta — chamado pela portaria a cada leitura de QR, antes do operador confirmar. Nunca
     * valida o ingresso (ver TicketService.lookupByCode).
     */
    @GetMapping("/by-code/{code}")
    public ResponseEntity<TicketLookupOutput> lookupByCode(@PathVariable String code) {
        return ResponseEntity.ok(ticketService.lookupByCode(code, CurrentUser.id()));
    }

    /** Chamado pela tela de portaria — dono da empresa ou equipe autorizada (CompanyMember ativo). */
    @PostMapping("/checkin")
    public ResponseEntity<Void> checkin(@Valid @RequestBody CheckinInput input) {
        ticketService.checkin(input.code(), CurrentUser.id());
        return ResponseEntity.ok().build();
    }

    @PatchMapping("/{id}/holder-name")
    public ResponseEntity<TicketOutput> updateHolderName(@PathVariable UUID id,
                                                          @Valid @RequestBody UpdateTicketHolderNameInput input) {
        return ResponseEntity.ok(ticketService.updateHolderName(id, CurrentUser.id(), input.holderName()));
    }

    @GetMapping("/{id}/pdf")
    public ResponseEntity<byte[]> pdf(@PathVariable UUID id) {
        byte[] pdf = ticketService.getPdf(id, CurrentUser.id());
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"ingresso.pdf\"")
                .body(pdf);
    }
}
