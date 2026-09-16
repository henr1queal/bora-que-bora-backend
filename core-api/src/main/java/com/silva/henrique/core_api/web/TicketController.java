package com.silva.henrique.core_api.web;

import com.silva.henrique.core_api.security.CurrentUser;
import com.silva.henrique.core_api.service.TicketService;
import com.silva.henrique.core_api.service.TicketTransferService;
import com.silva.henrique.core_api.web.dto.CheckinInput;
import com.silva.henrique.core_api.web.dto.InitiateTicketTransferInput;
import com.silva.henrique.core_api.web.dto.TicketLookupOutput;
import com.silva.henrique.core_api.web.dto.TicketOutput;
import com.silva.henrique.core_api.web.dto.TicketTransferOutput;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/tickets")
public class TicketController {

    private final TicketService ticketService;
    private final TicketTransferService ticketTransferService;

    public TicketController(TicketService ticketService, TicketTransferService ticketTransferService) {
        this.ticketService = ticketService;
        this.ticketTransferService = ticketTransferService;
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

    @GetMapping("/{id}/pdf")
    public ResponseEntity<byte[]> pdf(@PathVariable UUID id) {
        byte[] pdf = ticketService.getPdf(id, CurrentUser.id());
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"ingresso.pdf\"")
                .body(pdf);
    }

    /** Ingressos recebidos por transferência de outra conta — não aparecem em "meus pedidos" (não foram comprados). */
    @GetMapping("/me/received")
    public ResponseEntity<List<TicketOutput>> listReceived() {
        return ResponseEntity.ok(ticketService.listReceivedByHolder(CurrentUser.id()));
    }

    /**
     * Inicia a transferência de titularidade — só o titular atual (comprador, ou quem recebeu numa
     * transferência anterior). Não muda nada ainda: só manda o convite por e-mail. A troca de
     * verdade (clonar o ticket) só acontece quando o destinatário aceita, logado com o mesmo e-mail.
     */
    @PostMapping("/{id}/transfer")
    public ResponseEntity<TicketTransferOutput> initiateTransfer(@PathVariable UUID id,
                                                                  @Valid @RequestBody InitiateTicketTransferInput input) {
        return ResponseEntity.ok(ticketTransferService.initiate(id, CurrentUser.id(), input.recipientEmail()));
    }
}
