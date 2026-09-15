package br.com.silva.henrique.workerbookings.web;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import static org.assertj.core.api.Assertions.assertThat;

class CheckoutReturnControllerTest {

    @Test
    void checkoutReturn_redirecionaParaMeusPedidos() {
        CheckoutReturnController controller = new CheckoutReturnController("https://boraquebora.com.br");

        ResponseEntity<Void> response = controller.checkoutReturn();

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FOUND);
        assertThat(response.getHeaders().getLocation()).hasToString("https://boraquebora.com.br/pedidos");
    }

    /** Regressão: FRONTEND_ORIGIN com barra final gerava "https://site.com//pedidos" (barra dupla, 404 em muitos roteadores). */
    @Test
    void checkoutReturn_frontendOriginComBarraFinal_naoGeraBarraDupla() {
        CheckoutReturnController controller = new CheckoutReturnController("https://boraquebora.com.br/");

        ResponseEntity<Void> response = controller.checkoutReturn();

        assertThat(response.getHeaders().getLocation()).hasToString("https://boraquebora.com.br/pedidos");
    }

    @Test
    void checkoutReturn_multiplasOrigensSeparadasPorVirgula_usaAPrimeira() {
        CheckoutReturnController controller =
                new CheckoutReturnController("https://boraquebora.com.br, https://www.boraquebora.com.br/");

        ResponseEntity<Void> response = controller.checkoutReturn();

        assertThat(response.getHeaders().getLocation()).hasToString("https://boraquebora.com.br/pedidos");
    }
}
