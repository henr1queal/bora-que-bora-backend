# worldcup-tickets

Sistema de venda de ingressos genérico (qualquer tipo de evento), desenhado para rodar numa VPS única sem elasticidade automática — escala por réplicas fixas atrás de um load balancer, não por auto-scaling.

## Arquitetura

O sistema é dividido em três módulos Spring Boot independentes (cada um com seu próprio `pom.xml`, sem parent agregador), separados pelo **padrão de carga** de cada um, não por modismo de microsserviços:

```
                    ┌──────────┐
                    │  nginx   │  (load balancer, --scale friendly)
                    └────┬─────┘
                         │
                    ┌────▼──────┐                ┌─────────────────┐
                    │tickets-api│◀──────────────▶│ worker-bookings │
                    │(hot path) │  Redis Streams  │  (consumer)     │
                    └────┬──────┘                └─────┬───────────┘
                         │                              │
                    ┌────▼─────┐                  ┌─────▼─────┐
                    │  Redis   │◀── Redis Streams ─│ Postgres  │
                    │ (estoque)│      ▲            │ (shard-1) │
                    └────▲─────┘      │            └───────────┘
                         │            │
                    ┌────┴─────┐──────┘
                    │ core-api │
                    │ (gestão) │
                    └──────────┘
```

Mensageria assíncrona entre os três módulos é via **Redis Streams** (migrado de Kafka na Fase 4 — mais simples de operar em 2 VPS sem equipe de operação dedicada, dado o volume/padrão de uso real: filas ponto-a-ponto, sem necessidade de replay/particionamento).

### `core-api` (porta 8081)

Sistema de registro da plataforma: autenticação (JWT), empresas (produtoras), eventos, tipos de ingresso e lotes. CRUD síncrono comum, baixo tráfego — não precisa escalar junto com o hot path.

- **Autenticação**: um único cadastro de `User` (sem conta separada para "produtora") — qualquer usuário pode comprar ingressos e também pode criar uma empresa (máximo 1 por usuário) para publicar eventos. Autorização é feita por comparação de ownership (`companyId`), não por papéis/roles.
- **JWT**: access token curto (15 min, configurável) + refresh token opaco guardado no Redis (hash SHA-256, rotacionado a cada uso — uso duplicado de um refresh token já rotacionado é sinal de token roubado). O `companyId` do usuário vai como claim no access token, evitando uma consulta extra no client pra saber "qual é minha empresa".
- **Descrição de evento**: HTML sanitizado no servidor, na escrita, com allowlist (OWASP Java HTML Sanitizer) — nunca confia no HTML vindo do client.
- **Lotes (`Batch`)**: viram automaticamente por esgotamento (evento `batch-sold-out` vindo do `tickets-api` via Redis Streams) ou por data (`@Scheduled`), ou manualmente via endpoint. Toda virada publica o preço/estoque do novo lote ativo no Redis — é o `core-api` quem escreve nesse espelho, o `tickets-api` só lê.
- IDs são UUIDv7 (ordenável por tempo, melhor localidade de índice no Postgres que UUIDv4 aleatório).

### `tickets-api` (hot path)

Propositalmente **sem JPA/Postgres** — fica leve para escalar em N réplicas atrás do nginx sob pico de vendas. Reserva ingressos por `ticketTypeId` + quantidade (não por assento nomeado), decrementando o estoque atomicamente via script Lua no Redis (evita overselling sob concorrência sem precisar de round-trip de transação). Publica o checkout confirmado no Redis Stream `stream:tickets-checkout` para o `worker-bookings` processar de forma assíncrona; consome de volta `stream:order-failed` pra devolver estoque quando um pedido não vira venda.

Reservas ("holds") expiram em 10 minutos; um sweeper (`@Scheduled`) devolve o estoque de reservas não finalizadas.

### `worker-bookings` (consumer)

Consome o checkout via Redis Stream, resolve o preço autoritativo em Postgres (nunca confia em preço vindo da fila), calcula a taxa de conveniência, cobra (via `PaymentGateway` — mock ou Asaas real, com split de pagamento) e persiste o `Order`. Também consome eventos de cancelamento e processa estorno em massa. Tem uma rede de segurança (`PendingOrderExpirationJob`) que expira pedidos travados em `PENDING` caso o webhook da Asaas nunca chegue.

### Infra (`docker-compose.yml`)

- **nginx**: load balancer só na frente do `tickets-api` (hot path). `core-api` e `worker-bookings` não precisam de `--scale`.
- **postgres-shard-1**: única instância usada hoje. `postgres-shard-2` existe no compose mas está dormente — sharding é decisão deliberadamente adiada até haver volume real que justifique.
- **redis**: locks de reserva, refresh tokens, espelho de preço/estoque do lote ativo, e **Redis Streams** (mensageria assíncrona entre os 3 módulos — `stream:tickets-checkout`, `stream:batch-sold-out`, `stream:order-paid`, `stream:order-refund-requested`, `stream:event-cancelled`, `stream:order-failed`). Kafka foi removido na Fase 4: o padrão de uso real (filas ponto-a-ponto, sem necessidade de replay/particionamento) não justificava o custo operacional de rodar um broker Kafka em 2 VPS modestas sem equipe de operação dedicada.

`core-api` e `worker-bookings` compartilham a mesma instância física de Postgres mas cada um só migra (Flyway) e escreve nas tabelas que possui — cada um usa uma tabela de histórico de migration própria (`spring.flyway.table`), já que dividem o mesmo schema `public`.

## Rodando localmente

```bash
cp .env.example .env
docker compose up -d --build
```

Isso sobe a stack inteira: `nginx`, `core-api` (`localhost:8081`), `tickets-api` (via nginx, `localhost/tickets/*`), `worker-bookings`, Postgres e Redis (mensageria + estoque). O gateway de pagamento fica em modo `mock` por padrão — não depende de nada externo. As únicas variáveis realmente obrigatórias são `JWT_SECRET` e `ASAAS_WEBHOOK_AUTH_TOKEN` (gere com `openssl rand -base64 48` e `openssl rand -hex 32`, respectivamente): sem elas, `core-api`, `tickets-api` e `worker-bookings` recusam subir (fail-fast, sem fallback fraco).

Em profile `dev` (default do compose), o `core-api` roda um seeder na subida: se ainda não existir, cria um usuário produtor (`demo@boraquebora.dev` / `Demo1234!`) com empresa e um evento já publicado (com ingresso e lote ativo) — pronto pra testar sem precisar montar dado nenhum na mão.

Preferir rodar os módulos Spring Boot direto na IDE (mais rápido pra debugar)? Suba só a infra:

```bash
docker compose up -d postgres-shard-1 redis
```

Cada módulo tem defaults em `application.properties` que apontam para `localhost` nas portas expostas pelo compose (Postgres em `5431`, Redis em `6379`). Além da JDK 21, a IDE/shell precisa ter as mesmas variáveis obrigatórias do `.env` exportadas no ambiente — sem elas, o módulo recusa subir (mesmo fail-fast do compose): `JWT_SECRET` e `REDIS_PASSWORD` (core-api, tickets-api), `POSTGRES_USER`/`POSTGRES_PASSWORD` (core-api, worker-bookings), `ASAAS_WEBHOOK_AUTH_TOKEN` (worker-bookings).

O frontend (Next.js) fica num repositório separado, `bora-que-bora` — veja o README de lá.

### Testando pagamentos reais (Asaas sandbox)

Por padrão `PAYMENT_GATEWAY=mock` já cobre o fluxo de ponta a ponta sem depender de nada externo. Pra testar com o gateway real da Asaas:

1. Preencha `ASAAS_API_KEY` (sandbox) no `.env`.
2. A Asaas exige que as URLs de retorno do checkout e o webhook sejam públicas https (rejeita `localhost`) — suba um túnel com [ngrok](https://ngrok.com) (`NGROK_AUTHTOKEN` no `.env`, serviço `ngrok` já incluso no compose, aponta pro `worker-bookings:8082`).
3. Preencha `ASAAS_PUBLIC_URL` no `.env` com a URL gerada pelo túnel e `PAYMENT_GATEWAY=asaas`.
4. Cadastre o webhook no painel do sandbox da Asaas apontando pra `<ASAAS_PUBLIC_URL>/webhooks/asaas`, com o mesmo valor de `ASAAS_WEBHOOK_AUTH_TOKEN` do `.env`.

A URL do ngrok muda a cada restart do container (plano free) — repita os passos 3–4 quando isso acontecer.

## Fluxo de compra (resumo)

1. `POST /auth/register` ou `/auth/login` no `core-api` → cookie de sessão.
2. `POST /companies`, `POST /events`, `POST /events/{eventId}/ticket-types`, `POST /ticket-types/{id}/batches`, `POST /events/{id}/publish` → monta o catálogo. Tipo de ingresso e lote só podem ser criados/editados enquanto o evento está em rascunho; publicar exige que já exista ao menos um tipo de ingresso com um lote. O primeiro lote de uma série já nasce `ACTIVE` e publica preço/estoque no Redis.
3. `POST /tickets/booking` no `tickets-api` (via nginx) → reserva atômica, retorna `reservationId`.
4. `POST /tickets/checkout` → publica no Redis Stream `stream:tickets-checkout`, `worker-bookings` persiste o `Order` de forma assíncrona.
5. `GET /orders/me` no `core-api` → pedidos do usuário (lê a tabela que o `worker-bookings` escreve).

## Modelo de cobrança (taxa de serviço)

A taxa de serviço (`SERVICE_FEE_PERCENTAGE`, default 10%) é **somada** ao preço do ingresso — o
comprador paga `subtotal + taxa`, e a produtora recebe 100% do subtotal via split na Asaas (a
plataforma nunca desconta nada do valor do ingresso em si, nem divide a taxa com a produtora). Isso
é o mesmo modelo usado por Sympla, Eventbrite e Ingresse ("taxa de conveniência" à parte do valor do
ingresso) — não uma decisão isolada deste projeto.

A tarifa fixa que a própria Asaas cobra por checkout hospedado (`ASAAS_FIXED_FEE`, ~R$1,99) **não**
é repassada explicitamente ao comprador — ela sai da margem da plataforma (a taxa de serviço).
`BatchService.requireViablePrice` garante, na criação/edição de um lote, que a taxa de serviço
supere essa tarifa com uma folga mínima real (`MIN_PLATFORM_MARGIN`, default R$1,00) — sem essa
folga, um preço no limite exato geraria lucro líquido ~zero por unidade vendida, mesmo passando
numa validação só de "maior que zero". Cupons de desconto (se aplicados) reduzem o subtotal *antes*
de calcular a taxa de serviço, então o split pro organizador também diminui proporcionalmente — é a
produtora quem banca o desconto de um cupom que ela mesma criou, não a plataforma.

## Variáveis de ambiente relevantes

| Variável | Módulo | Default | Descrição |
|---|---|---|---|
| `JWT_SECRET` | core-api, tickets-api | **obrigatório** | Segredo HS256 (mesmo valor nos dois serviços — tickets-api valida o JWT emitido pelo core-api) — mínimo 32 bytes. Sem fallback: a aplicação recusa subir se não estiver definido |
| `JWT_ACCESS_EXPIRATION_MINUTES` | core-api | 15 | Validade do access token |
| `JWT_REFRESH_EXPIRATION_DAYS` | core-api | 30 | Validade do refresh token |
| `ROOT_ADMIN_EMAIL` | core-api | (vazio) | E-mail promovido a ROOT a cada subida (moderação de eventos, banimento de conta) — a conta precisa já existir |
| `FRONTEND_ORIGIN` | core-api, worker-bookings | `http://localhost:3000` | Origin(s) liberado(s) no CORS (com cookie) e destino do redirect pós-checkout/links de e-mail. Aceita **vários, separados por vírgula** (ex: com e sem `www`) — o CORS libera todos, mas redirect/e-mail sempre usam o **primeiro** da lista |
| `COOKIE_SECURE` | core-api | `false` | `true` em produção (HTTPS) — exigido pro cookie `Secure` |
| `COOKIE_DOMAIN` | core-api | (vazio, cookie "host-only") | Necessário se front e core-api forem **subdomínios diferentes** (ex: `seudominio.com.br` + `api.seudominio.com.br`) — sem isso o cookie de sessão fica preso ao domínio de quem emitiu e nunca chega no servidor do frontend, o que quebra especificamente a compra/reserva (Server Actions), mesmo com o resto do site funcionando normal. Defina com o ponto na frente: `.seudominio.com.br` |
| `BREVO_SMTP_HOST` | core-api, worker-bookings | `smtp-relay.brevo.com` | Host SMTP usado pra todo e-mail transacional (aprovação/recusa de evento, convite de equipe, confirmação de compra, estorno) |
| `BREVO_SMTP_PORT` | core-api, worker-bookings | 587 | Porta SMTP |
| `BREVO_SMTP_USERNAME` | core-api, worker-bookings | (vazio) | Login SMTP da conta Brevo — **sem isso, todo e-mail falha silenciosamente** (nunca derruba o fluxo de compra/estorno, só não envia) |
| `BREVO_SMTP_PASSWORD` | core-api, worker-bookings | (vazio) | Senha/chave SMTP da conta Brevo — mesma observação acima |
| `MAIL_FROM` | core-api, worker-bookings | `no-reply@boraquebora.com.br` | Remetente usado em todo e-mail transacional |
| `SERVICE_FEE_PERCENTAGE` | core-api, worker-bookings | 10 | Taxa de conveniência (%) — **acrescentada** ao subtotal (o comprador paga subtotal + taxa; a produtora recebe 100% do subtotal via split). Mesmo padrão de mercado do Sympla/Eventbrite/Ingresse (taxa de conveniência à parte, não split com a produtora nem descontada do valor do ingresso). Precisa ser o **mesmo valor** nos dois serviços (não há módulo compartilhado) |
| `ASAAS_FIXED_FEE` | core-api | 1.99 | Tarifa fixa que a Asaas desconta de todo checkout hospedado, antes do split — usada só pra validar se um preço de lote é viável (`BatchService.requireViablePrice`), nunca cobrada separadamente do comprador |
| `MIN_CHECKOUT_TOTAL` | core-api | 5.00 | Cobrança mínima absoluta que a Asaas aceita por checkout, independente de split — mesma validação acima |
| `MIN_PLATFORM_MARGIN` | core-api | 1.00 | Margem líquida mínima (taxa de serviço − tarifa fixa da Asaas) que um lote precisa garantir por unidade — sem isso, um preço no limite exato passava na validação mas dava lucro líquido ~zero pra plataforma (revisão do cálculo de taxa) |
| `PAYMENT_GATEWAY` | worker-bookings | `mock` | `mock` (dev local, sem depender da Asaas) ou `asaas` (cria checkout de verdade) |
| `ASAAS_BASE_URL` | worker-bookings | `https://api-sandbox.asaas.com` | trocar pra `https://api.asaas.com` em produção |
| `ASAAS_API_KEY` | worker-bookings | (vazio) | `access_token` da conta principal Asaas — **obrigatório em produção** |
| `ASAAS_PUBLIC_URL` | worker-bookings | (vazio) | URL pública (https) do túnel do webhook — só p/ `PAYMENT_GATEWAY=asaas` (ver "Testando pagamentos reais") |
| `NGROK_AUTHTOKEN` | serviço `ngrok` | (vazio) | authtoken de https://dashboard.ngrok.com — só p/ testar pagamento real localmente |
| `ASAAS_WEBHOOK_AUTH_TOKEN` | worker-bookings | **obrigatório** | token que a Asaas devolve no header `asaas-access-token` em cada webhook — registrar o mesmo valor ao criar o webhook na Asaas (`POST /v3/webhooks`). Sem fallback: a aplicação recusa subir se não estiver definido |
| `OCI_S3_*` | core-api | (vazio) | credenciais da Oracle Object Storage (upload de imagem de capa do evento) — vazio desabilita o upload (503) sem quebrar o resto |
| `RESERVATION_HOLD_MINUTES` | tickets-api | 10 | Janela de uma reserva antes de expirar |
| `ORDER_PENDING_TIMEOUT_MINUTES` | worker-bookings | 60 | Rede de segurança: força FAILED (e libera estoque) num pedido travado em PENDING além desse tempo, caso o webhook `CHECKOUT_EXPIRED` da Asaas nunca chegue |
| `ORDER_PENDING_CHECK_INTERVAL_MS` | worker-bookings | 300000 (5 min) | De quanto em quanto tempo o job acima varre pedidos travados |
| `STOCK_RECONCILIATION_INTERVAL_MS` | core-api | 600000 (10 min) | De quanto em quanto tempo o job compara Redis×Postgres e loga discrepância (só visibilidade, não corrige sozinho) |
| `POSTGRES_HOST` / `POSTGRES_PORT` | core-api, worker-bookings | localhost / 5431 | Dentro do compose: `postgres-shard-1` / `5432` |
| `POSTGRES_USER` / `POSTGRES_PASSWORD` | core-api, worker-bookings, postgres-shard-1 | **obrigatório** | Credenciais do Postgres — gere a senha com `openssl rand -hex 20`. Sem fallback: recusa subir sem elas |
| `REDIS_HOST` | core-api, tickets-api, worker-bookings | localhost | Nome do serviço dentro do compose (`redis`) — em produção já vem fixo assim no `docker-compose.app.yml`, não precisa configurar |
| `REDIS_PASSWORD` | core-api, tickets-api, worker-bookings, redis | **obrigatório** | Senha do Redis (`requirepass`) — gere com `openssl rand -hex 20`. Sem fallback: recusa subir sem ela. Também usado pela mensageria via Redis Streams |
| `REDIS_DATABASE` | core-api, tickets-api, worker-bookings | 0 | Índice lógico do Redis (0-15) — só mude se o Redis daquela VPS já for compartilhado com outra aplicação (evita colisão de chave). Os 3 serviços precisam usar o **mesmo** valor entre si |
| `REDIS_LETTUCE_POOL_ENABLED` | tickets-api | `false` | Pool de conexão real do Lettuce em vez de 1 conexão compartilhada — desligado por padrão (validado sob carga sem isso), ligar só se um teste de carga (`scripts/load-test/`) mostrar necessidade real |
| `REDIS_LETTUCE_POOL_MAX_ACTIVE` | tickets-api | 200 | Conexões simultâneas no pool, se `REDIS_LETTUCE_POOL_ENABLED=true` |
| `TOMCAT_MAX_THREADS` | tickets-api | 200 (mesmo default do Spring) | Requisições simultâneas processadas pelo Tomcat — só subir **depois** do pool do Lettuce acima já estar ligado e testado; sozinho (sem pool) já testamos e piora |
| `TOMCAT_ACCEPT_COUNT` | tickets-api | 100 (mesmo default do Spring) | Fila de conexões esperando uma thread livre, antes do SO começar a recusar/derrubar a conexão (aparece como erro de conexão, não um 5xx de verdade) |

## Deploy em produção (duas VPS)

O `docker-compose.yml` da raiz é só pra **desenvolvimento local** (tudo numa máquina só, com `SPRING_PROFILES_ACTIVE=dev` ligando o seeder de dados de teste). Produção usa dois arquivos separados:

- **`docker-compose.app.yml`** (VPS de aplicação): `nginx`, `redis`, `tickets-api`, `core-api`, `worker-bookings`. Usa `.env.app.example` como base.
- **`docker-compose.db.yml`** (VPS de banco): só `postgres-shard-1`. Usa `.env.db.example` como base.

O Redis mora na VPS de aplicação, não na de banco: é usado no caminho quente de reserva de ingresso (lock de estoque, fila de streams), junto dos serviços que o chamam — evita um salto de rede extra em cada requisição de compra. Não é dado durável (Postgres é a fonte de verdade), então não precisa estar perto dele. Só o Postgres cruza a rede entre as duas VPS; nenhuma delas expõe banco pra internet pública.

Se a VPS de banco já for compartilhada com outro projeto (Postgres nativo já rodando, sem Docker) — comum em VPS que você já usa pra outra coisa — `docker-compose.db.yml` nem chega a ser necessário: crie um usuário e um banco só deste projeto dentro do Postgres que já existe (`CREATE USER`/`CREATE DATABASE ... OWNER ...`) e aponte `DB_HOST`/`POSTGRES_USER`/`POSTGRES_PASSWORD` pra isso.

### 1. Rede privada entre as duas VPS

**Se o provedor oferecer rede privada nativa** (comum em Hetzner, DigitalOcean VPC, Vultr, etc.): ative-a entre as duas VPS e anote o IP privado de cada uma (normalmente algo como `10.x.x.x` ou `192.168.x.x`).

**Se não oferecer**, suba um túnel WireGuard entre as duas VPS:

```bash
# nas duas VPS
sudo apt install wireguard
wg genkey | tee privatekey | wg pubkey > publickey
```

Na VPS de banco, `/etc/wireguard/wg0.conf`:
```ini
[Interface]
PrivateKey = <privatekey da VPS de banco>
Address = 10.99.0.1/24
ListenPort = 51820

[Peer]
PublicKey = <publickey da VPS de aplicação>
AllowedIPs = 10.99.0.2/32
Endpoint = <IP público da VPS de aplicação>:51820
```

Na VPS de aplicação, `/etc/wireguard/wg0.conf` (espelhado):
```ini
[Interface]
PrivateKey = <privatekey da VPS de aplicação>
Address = 10.99.0.2/24
ListenPort = 51820

[Peer]
PublicKey = <publickey da VPS de banco>
AllowedIPs = 10.99.0.1/32
Endpoint = <IP público da VPS de banco>:51820
```

Em ambas: `sudo wg-quick up wg0` (e `sudo systemctl enable wg-quick@wg0` pra persistir no boot). O "IP privado" de cada VPS, pra tudo abaixo, passa a ser o IP da interface `wg0` (`10.99.0.1` pro banco, `10.99.0.2` pra aplicação).

### 2. Firewall na VPS de banco

Só o Postgres (5432) precisa ser alcançável pela VPS de aplicação agora (Redis não mora mais aqui). Além do bind em `DB_BIND_ADDRESS` (que já restringe a interface), reforce com firewall — só a VPS de aplicação pode alcançar 5432:

```bash
sudo ufw default deny incoming
sudo ufw allow from <IP privado da VPS de aplicação> to any port 5432 proto tcp
sudo ufw allow 22/tcp   # SSH — ajuste pro seu caso (idealmente restrito por IP também)
sudo ufw enable
```

**Cuidado com `ufw`/`iptables` direto na instância** — uma regra errada pode derrubar seu próprio acesso SSH e travar a VPS. Numa VPS de nuvem (OCI, AWS, Azure, GCP...), prefira o firewall **da própria nuvem** (Security List/Security Group, configurado pelo painel web) em vez de `ufw`: ele nunca tranca o SSH por engano (é uma camada fora da instância, dá pra desfazer pelo painel mesmo que a instância pare de responder), e o efeito é o mesmo — restringir a origem que pode alcançar cada porta. Se a VPS de banco já for compartilhada com outro projeto (Postgres nativo já rodando), adicione uma regra nova pra porta 5432 liberando só o IP público da VPS de aplicação — sem mexer nas regras que já existem pros outros projetos.

### 3. Checklist de deploy (primeira vez)

**Na VPS de banco:**
1. Instalar Docker + Docker Compose (se a VPS não tiver um Postgres nativo já rodando pra outro projeto — nesse caso, pule pro item 4).
2. Configurar rede privada/WireGuard (passo 1 acima) — anotar o IP privado desta VPS.
3. Clonar o repositório (só necessário se for usar `docker-compose.db.yml`; se for reaproveitar um Postgres nativo já existente, pule esse passo).
4. **Postgres via Docker**: `cp .env.db.example .env` e preencher `DB_BIND_ADDRESS` (IP privado desta VPS) e `POSTGRES_PASSWORD` (gerar com `openssl rand -hex 20`); depois `docker compose -f docker-compose.db.yml up -d --build`.
   **Postgres nativo já existente**: crie um banco e um usuário só deste projeto, sem reaproveitar credenciais de outro projeto:
   ```sql
   sudo -u postgres psql
   CREATE USER worldcup_app WITH ENCRYPTED PASSWORD 'gere-uma-senha-forte';
   CREATE DATABASE db_worldcup_shard1 OWNER worldcup_app;
   ```
5. Configurar firewall (passo 2 acima) — pela nuvem, não por `ufw`, se a VPS já tiver outros serviços rodando.
6. Confirmar que **não** dá pra conectar em 5432 a partir de fora da rede privada/IP liberado (testar de outra máquina, ou `nmap` no IP público).

**Na VPS de aplicação:**
1. Instalar Docker + Docker Compose.
2. Configurar rede privada/WireGuard (mesmo passo, IP privado desta VPS deve bater com o `AllowedIPs`/config acima).
3. Clonar o repositório.
4. `cp .env.app.example .env` e preencher **todas** as variáveis obrigatórias: `DB_HOST` (IP/endereço onde o Postgres da VPS de banco escuta), `POSTGRES_USER`/`POSTGRES_PASSWORD` (o usuário/banco criado no passo 4 acima), `REDIS_PASSWORD` (gerar um valor **novo**, com `openssl rand -hex 20` — o Redis roda nesta própria VPS agora, não precisa bater com nada da VPS de banco), `JWT_SECRET` (gerar com `openssl rand -base64 48`), `FRONTEND_ORIGIN` (domínio real do frontend), `ASAAS_API_KEY` (chave de **produção**, não sandbox), `ASAAS_PUBLIC_URL` (domínio público desta VPS — sem ngrok, a VPS já é pública), `ASAAS_WEBHOOK_AUTH_TOKEN` (gerar com `openssl rand -hex 32`).
5. **O `nginx` deste compose não escuta 80/443 direto** — numa VPS que já hospeda outros sites, essas portas já pertencem a um proxy nativo (nginx/Apache já instalado, fora do Docker). Este container só escuta em `127.0.0.1:8091` (configurável via `APP_NGINX_PORT`); é esse proxy nativo que fala com ele, e é ele quem termina HTTPS. Recomendação de dois domínios (ou subdomínios), não um só:
   - `api.seudominio.com` → backend (este compose, via `127.0.0.1:8091`).
   - `seudominio.com` (ou `www.`) → frontend (`bora-que-bora-frontend`, deploy separado — ver o `README`/Dockerfile daquele repo).

   Pra cada domínio, no Cloudflare: registro `A` (proxy/nuvem laranja ligada) apontando pro IP desta VPS, modo SSL/TLS **"Full (strict)"**, certificado gerado em SSL/TLS → Origin Server → Create Certificate (válido por até 15 anos). Salve em `config/certs/origin.pem`/`origin.key` (pode reaproveitar o mesmo par de arquivos pros dois domínios se gerar um certificado com os dois SANs, ou gerar um par por domínio). Sem Cloudflare: Certbot/Let's Encrypt por domínio, renovando a cada ~90 dias.

   No proxy nativo, adicione um novo site (`/etc/nginx/sites-available/api.seudominio.com`, com `ln -s` pra `sites-enabled/`, no mesmo padrão dos sites que já existem nessa VPS) terminando TLS e com `proxy_pass http://127.0.0.1:8091;` (mais os headers de sempre: `Host`, `X-Real-IP`, `X-Forwarded-For`, `X-Forwarded-Proto`). Repita pro domínio do frontend, apontando pra porta dele (`127.0.0.1:3010` por padrão — ver o compose daquele repo).

   `COOKIE_SECURE=true` só funciona de verdade com HTTPS de verdade — sem isso, o navegador ignora o cookie de sessão.

   Como esse é o layout de **dois subdomínios** (frontend na raiz, `api.` pro backend), defina também `COOKIE_DOMAIN=.seudominio.com.br` (com o ponto na frente) — sem isso o cookie de sessão fica preso ao domínio de quem o emitiu (`api.seudominio.com.br`) e nunca chega no servidor do frontend, quebrando especificamente a compra/reserva (que passa por Server Actions do Next.js), mesmo com login/navegação parecendo normais.
6. `docker compose -f docker-compose.app.yml up -d --build` (ou `docker-compose`, com hífen, se essa VPS tiver a versão antiga — confirme com `docker compose version` / `docker-compose --version`).

   **Depois de QUALQUER deploy que recrie `tickets-api`, `core-api` ou `worker-bookings`** (o `up -d --build` acima já faz isso), reinicie o nginx deste stack em seguida: `docker compose -f docker-compose.app.yml restart nginx`. O `config/nginx.conf` resolve o IP de cada serviço uma vez só, na subida (pra poder reaproveitar conexão com `keepalive` em vez de abrir uma nova a cada request — ver comentário no arquivo); se o container de um deles for recriado com um IP novo e o nginx não for reiniciado, ele insiste no IP antigo e passa a devolver 502 em tudo daquele serviço.
7. Cadastrar o webhook no painel de **produção** da Asaas (não sandbox) apontando pra `https://api.seudominio.com/webhooks/asaas`, com o mesmo valor de `ASAAS_WEBHOOK_AUTH_TOKEN`.
8. Testar uma compra de ponta a ponta antes de divulgar: registrar conta, publicar um evento de teste, comprar um ingresso, confirmar que o webhook chega e o ingresso é gerado. Rodar `scripts/load-test/` também é recomendado antes de anunciar um evento grande — ver o README dessa pasta.
9. Deploy do frontend (`bora-que-bora-frontend`, mesma VPS ou outra): `cp .env.production.example .env`, preencher `CORE_API_URL`/`NEXT_PUBLIC_CORE_API_URL`/`TICKETS_API_URL=https://api.seudominio.com` e `SITE_URL=https://seudominio.com`, depois `docker compose up -d --build`. **O backend precisa já estar de pé e alcançável nessa URL antes desse build** — o `next build` gera `sitemap.xml` estático buscando eventos reais da API, então falha se o backend não responder durante o build.

**Cuidado ao rodar os comandos acima**: se por algum motivo os dois `.env.*.example` e um `.env` de dev convivessem no mesmo diretório (não é o caso numa VPS com clone limpo, já que `.env` é `.gitignore`d), o Docker Compose carrega automaticamente qualquer `.env` do diretório atual **independente** de qual `-f` foi passado — na dúvida, use `docker compose --env-file .env -f docker-compose.app.yml ...` explicitamente.

## Limitações conhecidas (trade-offs deliberados do MVP)

- **Sharding**: só `postgres-shard-1` está em uso. Lógica de roteamento por shard não foi implementada — seria abstração prematura sem volume real que a justifique.
- **Gateway de pagamento**: `PaymentGateway` (`worker-bookings`) tem duas implementações — `MockPaymentGateway` (default, `payment.gateway=mock`) e `AsaasPaymentGateway` (real, `payment.gateway=asaas` — já testado de ponta a ponta contra o sandbox, split incluso). Split de pagamento via Asaas: a produtora cria a própria conta Asaas por fora e só cola o `walletId` dela (`POST /companies/{id}/payment-account`, no `core-api`) — a plataforma nunca cria subconta em nome dela (isso exigiria a conta principal ser CNPJ; o `walletId` colado ainda não é validado como real, fica pra depois). Publicar um evento (`POST /events/{id}/publish`) exige que a empresa já tenha um `walletId` vinculado. No checkout (`POST /tickets/checkout`), o comprador manda nome/e-mail/CPF/telefone/endereço em vez de dado de cartão — o `worker-bookings` cria um Checkout hospedado na Asaas (`POST /v3/checkouts`, com `splits`) e o comprador paga direto lá, fora do nosso sistema. O pedido nasce `PENDING` com um `paymentUrl`; só vira `PAID` (e só aí o estoque é decrementado) quando o webhook `POST /webhooks/asaas` confirma — autenticado por token (`ASAAS_WEBHOOK_AUTH_TOKEN`) e idempotente (update condicional, reentrega de webhook não duplica efeito). Ver seção "Testando pagamentos reais" acima pra expor o webhook publicamente via ngrok. `RefundService` resolve o ID do *payment* sob demanda na hora do estorno (`resolvePaymentReference`). Cancelamento de evento (`event-cancelled`) trata `PENDING` e `PAID` de forma diferente: pedido `PENDING` nunca foi cobrado, então só vira `CANCELLED` direto (sem chamar a Asaas) e libera o estoque; só pedido `PAID` passa pelo estorno de verdade. Confirmado no sandbox (achado 9.1 do `AUDITORIA.md`): a Asaas reverte o split automaticamente num estorno total, debitando de volta o saldo do organizador — por isso `AsaasPaymentGateway.refund()` não precisa mandar `splitRefunds` explícito.
- **Consistência Postgres↔Redis do estoque**: durante a janela em que um lote está `ACTIVE`, a verdade "quente" do estoque é o Redis; o Postgres só reflete o estoque real quando o `worker-bookings` confirma um pedido pago.
