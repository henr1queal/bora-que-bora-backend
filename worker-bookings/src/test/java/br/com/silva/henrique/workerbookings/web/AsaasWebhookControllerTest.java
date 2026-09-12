package br.com.silva.henrique.workerbookings.web;

import br.com.silva.henrique.workerbookings.service.AsaasWebhookService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

@ExtendWith(MockitoExtension.class)
class AsaasWebhookControllerTest {

    @Mock
    private AsaasWebhookService webhookService;

    @Test
    void construtor_tokenNulo_falhaAoSubir() {
        assertThatThrownBy(() -> new AsaasWebhookController(webhookService, null))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void construtor_tokenEmBranco_falhaAoSubir() {
        assertThatThrownBy(() -> new AsaasWebhookController(webhookService, "   "))
                .isInstanceOf(IllegalStateException.class);
    }
}
