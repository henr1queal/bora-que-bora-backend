package br.com.silva.henrique.workerbookings.web;

import br.com.silva.henrique.workerbookings.records.AsaasWebhookEventDTO;
import br.com.silva.henrique.workerbookings.service.AsaasWebhookService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

@RestController
@RequestMapping("/webhooks/asaas")
public class AsaasWebhookController {

    private final AsaasWebhookService webhookService;
    private final byte[] expectedToken;

    public AsaasWebhookController(AsaasWebhookService webhookService,
                                   @Value("${asaas.webhook-auth-token}") String expectedToken) {
        if (expectedToken == null || expectedToken.isBlank()) {
            throw new IllegalStateException(
                    "ASAAS_WEBHOOK_AUTH_TOKEN não configurado — defina a variável de ambiente antes de subir a aplicação.");
        }
        this.webhookService = webhookService;
        this.expectedToken = expectedToken.getBytes(StandardCharsets.UTF_8);
    }

    @PostMapping
    public ResponseEntity<Void> receive(@RequestHeader(value = "asaas-access-token", required = false) String receivedToken,
                                         @RequestBody AsaasWebhookEventDTO event) {
        if (receivedToken == null
                || !MessageDigest.isEqual(receivedToken.getBytes(StandardCharsets.UTF_8), expectedToken)) {
            return ResponseEntity.status(401).build();
        }
        webhookService.process(event);
        return ResponseEntity.ok().build();
    }
}
