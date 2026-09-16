package com.silva.henrique.core_api.web;

import com.silva.henrique.core_api.security.CurrentUser;
import com.silva.henrique.core_api.service.TicketTransferService;
import com.silva.henrique.core_api.web.dto.TicketTransferDetailsOutput;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/ticket-transfers")
public class TicketTransferController {

    private final TicketTransferService ticketTransferService;

    public TicketTransferController(TicketTransferService ticketTransferService) {
        this.ticketTransferService = ticketTransferService;
    }

    /**
     * Público de propósito (mesmo modelo de confiança do link de redefinição de senha: posse do
     * token = autorização de leitura) — a página de aceite precisa mostrar "você foi convidado pro
     * evento X" e decidir entre "Entrar"/"Criar conta" ANTES de exigir sessão.
     */
    @GetMapping("/{token}")
    public ResponseEntity<TicketTransferDetailsOutput> details(@PathVariable UUID token) {
        return ResponseEntity.ok(ticketTransferService.getPublicDetails(token));
    }

    /** Autenticado — exige que o e-mail da conta logada seja o mesmo do convite. */
    @PostMapping("/{token}/accept")
    public ResponseEntity<Void> accept(@PathVariable UUID token) {
        ticketTransferService.accept(token, CurrentUser.id());
        return ResponseEntity.noContent().build();
    }

    /** Só quem iniciou a transferência pode cancelar um convite ainda pendente. */
    @PostMapping("/{token}/cancel")
    public ResponseEntity<Void> cancel(@PathVariable UUID token) {
        ticketTransferService.cancel(token, CurrentUser.id());
        return ResponseEntity.noContent().build();
    }
}
