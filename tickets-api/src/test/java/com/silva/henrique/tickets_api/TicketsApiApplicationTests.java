package com.silva.henrique.tickets_api;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

// security.jwt.secret não tem mais default fraco (fail-fast em produção) — o contexto de teste
// precisa de um valor próprio, já que não sobe via docker-compose/.env aqui.
@SpringBootTest(properties = "security.jwt.secret=test-secret-com-pelo-menos-32-bytes-de-tamanho!!")
class TicketsApiApplicationTests {

	@Test
	void contextLoads() {
	}

}
