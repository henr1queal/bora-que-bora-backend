package br.com.silva.henrique.workerbookings.web;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;

/**
 * A Asaas exige que success/cancel/expiredUrl do checkout sejam URLs públicas https (rejeita
 * localhost) — como só o worker-bookings tem túnel público (pro webhook), este endpoint mora aqui e
 * só redireciona o navegador de volta pro frontend de verdade.
 */
@RestController
public class CheckoutReturnController {

    private final String frontendOrigin;

    public CheckoutReturnController(@Value("${app.frontend-origin}") String frontendOrigin) {
        this.frontendOrigin = frontendOrigin;
    }

    @GetMapping("/checkout-return")
    public ResponseEntity<Void> checkoutReturn() {
        return ResponseEntity.status(HttpStatus.FOUND)
                .location(URI.create(frontendOrigin + "/pedidos/retorno"))
                .build();
    }
}
