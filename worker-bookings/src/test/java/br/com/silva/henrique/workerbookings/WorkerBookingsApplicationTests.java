package br.com.silva.henrique.workerbookings;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

// asaas.webhook-auth-token não tem mais default fraco (fail-fast em produção) — o contexto de teste
// precisa de um valor próprio, já que não sobe via docker-compose/.env aqui.
@SpringBootTest(properties = "asaas.webhook-auth-token=test-webhook-token")
class WorkerBookingsApplicationTests {

    @Test
    void contextLoads() {
    }

}
