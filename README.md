# worldcup-tickets

Sistema de venda de ingressos genérico (qualquer tipo de evento), desenhado para rodar numa VPS única sem elasticidade automática — escala por réplicas fixas atrás de um load balancer, não por auto-scaling.

## Arquitetura

O sistema é dividido em três módulos Spring Boot independentes (cada um com seu próprio `pom.xml`, sem parent agregador), separados pelo **padrão de carga** de cada um, não por modismo de microsserviços:

```
                    ┌──────────┐
                    │  nginx   │  (load balancer, --scale friendly)
                    └────┬─────┘
                         │
                    ┌────▼─────┐        ┌──────────┐
                    │tickets-api│───────▶│  Kafka   │
                    │(hot path) │        └────┬─────┘
                    └────┬─────┘             │
                         │              ┌─────▼──────────┐
                    ┌────▼─────┐        │ worker-bookings │
                    │  Redis   │◀───────│  (consumer)     │
                    └────▲─────┘        └─────┬──────────┘
                         │                    │
                    ┌────┴─────┐         ┌────▼─────┐
                    │ core-api │────────▶│ Postgres │
                    │ (gestão) │         │ (shard-1)│
                    └──────────┘         └──────────┘
```

### `core-api` (porta 8081)

Sistema de registro da plataforma: autenticação (JWT), empresas (produtoras), eventos, tipos de ingresso e lotes. CRUD síncrono comum, baixo tráfego — não precisa escalar junto com o hot path.

- **Autenticação**: um único cadastro de `User` (sem conta separada para "produtora") — qualquer usuário pode comprar ingressos e também pode criar uma empresa (máximo 1 por usuário) para publicar eventos. Autorização é feita por comparação de ownership (`companyId`), não por papéis/roles.
- **JWT**: access token curto (15 min, configurável) + refresh token opaco guardado no Redis (hash SHA-256, rotacionado a cada uso — uso duplicado de um refresh token já rotacionado é sinal de token roubado). O `companyId` do usuário vai como claim no access token, evitando uma consulta extra no client pra saber "qual é minha empresa".
- **Descrição de evento**: HTML sanitizado no servidor, na escrita, com allowlist (OWASP Java HTML Sanitizer) — nunca confia no HTML vindo do client.
- **Lotes (`Batch`)**: viram automaticamente por esgotamento (evento Kafka vindo do `tickets-api`) ou por data (`@Scheduled`), ou manualmente via endpoint. Toda virada publica o preço/estoque do novo lote ativo no Redis — é o `core-api` quem escreve nesse espelho, o `tickets-api` só lê.
- IDs são UUIDv7 (ordenável por tempo, melhor localidade de índice no Postgres que UUIDv4 aleatório).

### `tickets-api` (hot path)

Propositalmente **sem JPA/Postgres** — fica leve para escalar em N réplicas atrás do nginx sob pico de vendas. Reserva ingressos por `ticketTypeId` + quantidade (não por assento nomeado), decrementando o estoque atomicamente via script Lua no Redis (evita overselling sob concorrência sem precisar de round-trip de transação). Publica o checkout confirmado no Kafka para o `worker-bookings` processar de forma assíncrona.

Reservas ("holds") expiram em 5 minutos; um sweeper (`@Scheduled`) devolve o estoque de reservas não finalizadas.

### `worker-bookings` (consumer)

Consome o checkout do Kafka, resolve o preço autoritativo em Postgres (nunca confia em preço vindo da fila), calcula a taxa de conveniência, cobra (via `PaymentGateway` — hoje um mock, interface pronta para plugar um gateway real com split de pagamento) e persiste o `Order`. Também consome eventos de cancelamento e processa estorno em massa.

### Infra (`docker-compose.yml`)

- **nginx**: load balancer só na frente do `tickets-api` (hot path). `core-api` e `worker-bookings` não precisam de `--scale`.
- **postgres-shard-1**: única instância usada hoje. `postgres-shard-2` existe no compose mas está dormente — sharding é decisão deliberadamente adiada até haver volume real que justifique.
- **redis**: locks de reserva, refresh tokens, espelho de preço/estoque do lote ativo.
- **kafka**: broker único (KRaft), tópicos `tickets-checkout`, `batch-sold-out`, `event-cancelled`.

`core-api` e `worker-bookings` compartilham a mesma instância física de Postgres mas cada um só migra (Flyway) e escreve nas tabelas que possui — cada um usa uma tabela de histórico de migration própria (`spring.flyway.table`), já que dividem o mesmo schema `public`.

## Rodando localmente

Suba só a infra e rode os três módulos Spring Boot direto na IDE (mais rápido para debugar):

```bash
docker compose up -d postgres-shard-1 redis kafka
```

Cada módulo tem defaults em `application.properties` que apontam para `localhost` nas portas expostas pelo compose (Postgres em `5431`, Redis em `6379`, Kafka em `9094`/`9092`). Não precisa configurar nada extra na IDE além da JDK 21.

Ou suba a stack inteira containerizada (simula o ambiente da VPS, útil para validar antes de um deploy):

```bash
docker compose up --build -d postgres-shard-1 redis kafka core-api worker-bookings tickets-api nginx
```

Endpoints ficam em `localhost:8081` (`core-api`) e `localhost/tickets/*` (`tickets-api`, via nginx).

## Fluxo de compra (resumo)

1. `POST /auth/register` ou `/auth/login` no `core-api` → token.
2. `POST /companies`, `POST /events`, `POST /events/{id}/publish`, `POST /events/{eventId}/ticket-types`, `.../publish`, `POST /ticket-types/{id}/batches` → monta o catálogo. O primeiro lote de uma série já nasce `ACTIVE` e publica preço/estoque no Redis.
3. `POST /tickets/booking` no `tickets-api` (via nginx) → reserva atômica, retorna `reservationId`.
4. `POST /tickets/checkout` → publica no Kafka, `worker-bookings` persiste o `Order` de forma assíncrona.
5. `GET /orders/me` no `core-api` → pedidos do usuário (lê a tabela que o `worker-bookings` escreve).

## Variáveis de ambiente relevantes

| Variável | Módulo | Default | Descrição |
|---|---|---|---|
| `JWT_SECRET` | core-api | (dev only) | Segredo HS256 — **sobrescrever em produção**, mínimo 32 bytes |
| `JWT_ACCESS_EXPIRATION_MINUTES` | core-api | 15 | Validade do access token |
| `JWT_REFRESH_EXPIRATION_DAYS` | core-api | 30 | Validade do refresh token |
| `SERVICE_FEE_PERCENTAGE` | worker-bookings | 10 | Taxa de conveniência (%) sobre o subtotal |
| `PAYMENT_GATEWAY` | worker-bookings | `mock` | `mock` (dev local, sem depender da Asaas) ou `asaas` (cria checkout de verdade) |
| `ASAAS_BASE_URL` | worker-bookings | `https://api-sandbox.asaas.com` | trocar pra `https://api.asaas.com` em produção |
| `ASAAS_API_KEY` | worker-bookings | (vazio) | `access_token` da conta principal Asaas — **obrigatório em produção** |
| `ASAAS_WEBHOOK_AUTH_TOKEN` | worker-bookings | (dev only) | token que a Asaas devolve no header `asaas-access-token` em cada webhook — **sobrescrever em produção**, e registrar o mesmo valor ao criar o webhook na Asaas (`POST /v3/webhooks`) |
| `RESERVATION_HOLD_MINUTES` | tickets-api | 5 | Janela de uma reserva antes de expirar |
| `POSTGRES_HOST` / `POSTGRES_PORT` | core-api, worker-bookings | localhost / 5431 | Dentro do compose: `postgres-shard-1` / `5432` |
| `REDIS_HOST` | core-api, tickets-api | localhost | Dentro do compose: `redis` |
| `KAFKA_BOOTSTRAP_SERVERS` | todos | localhost:9094 | Dentro do compose: `kafka:9092` |

## Limitações conhecidas (trade-offs deliberados do MVP)

- **Sharding**: só `postgres-shard-1` está em uso. Lógica de roteamento por shard não foi implementada — seria abstração prematura sem volume real que a justifique.
- **Gateway de pagamento**: `PaymentGateway` (`worker-bookings`) tem duas implementações — `MockPaymentGateway` (default, `payment.gateway=mock`) e `AsaasPaymentGateway` (real, `payment.gateway=asaas`). Split de pagamento via Asaas: a produtora cria a própria conta Asaas por fora e só cola o `walletId` dela (`POST /companies/{id}/payment-account`, no `core-api`) — a plataforma nunca cria subconta em nome dela (isso exigiria a conta principal ser CNPJ). Publicar um evento (`POST /events/{id}/publish`) exige que a empresa já tenha um `walletId` vinculado. No checkout (`POST /tickets/checkout`), o comprador manda nome/e-mail/CPF/telefone/endereço em vez de dado de cartão — o `worker-bookings` cria um Checkout hospedado na Asaas (`POST /v3/checkouts`, com `splits`) e o comprador paga direto lá, fora do nosso sistema. O pedido nasce `PENDING` com um `paymentUrl`; só vira `PAID` (e só aí o estoque é decrementado) quando o webhook `POST /webhooks/asaas` confirma — autenticado por token (`ASAAS_WEBHOOK_AUTH_TOKEN`) e idempotente (update condicional, reentrega de webhook não duplica efeito). URLs de `callback` do checkout ainda são placeholders — trocar quando o frontend existir. Resolver o ID do *payment* pro estorno funcionar por completo ainda não foi implementado (fica pra quando formos mexer no fluxo de cancelamento/estorno de verdade).
- **Consistência Postgres↔Redis do estoque**: durante a janela em que um lote está `ACTIVE`, a verdade "quente" do estoque é o Redis; o Postgres só reflete o estoque real quando o `worker-bookings` confirma um pedido pago.
- **nginx** só está configurado para o `tickets-api`. Colocar o `core-api` atrás do mesmo domínio público é trabalho isolado, futuro.
