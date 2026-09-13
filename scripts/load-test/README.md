# Teste de carga — simulação de "drop" de alta demanda

Ferramenta pra responder uma pergunta concreta: **"se 10 mil pessoas tentarem comprar ingresso no
mesmo segundo, o que acontece?"** — sem esperar isso acontecer de verdade com clientes reais.

## O que ela faz

1. Cria, via API real, um evento de teste (sempre `DRAFT`, nunca fica público) com N lotes
   sequenciais — exatamente como um evento de verdade com "lote 1", "lote 2" etc.
2. Gera milhares de compradores **distintos e válidos** sem precisar cadastrar ninguém de verdade
   (ver "Por que tokens forjados?" abaixo).
3. Dispara as reservas em **ondas** de até `--max-concorrencia` (default 1000) — dentro de cada
   onda, todo mundo sai exatamente junto (`Barrier`); entre ondas, sem sincronização, uma atrás da
   outra. Isso evita estourar o limite de threads da sua máquina (cada uma tem um teto diferente)
   sem perder o essencial: uma rajada bem concentrada no tempo contra `POST /tickets/booking`.
4. Mostra: quantas reservas foram confirmadas, quantas falharam (e por quê), latência
   (p50/p95/p99/máxima) por tipo de resposta, e confere no Redis se sobrou estoque não vendido.
5. Cancela o evento de teste no final (a menos que você passe `--manter-evento`).

## Como rodar

De preferência **de fora da VPS** (do seu computador, por exemplo) — assim o teste passa pelo
caminho real que um comprador percorre (Cloudflare incluso), não um atalho local.

Em sistemas Linux mais novos, `pip install` direto no sistema é bloqueado — use um ambiente
virtual:

```bash
python3 -m venv venv
source venv/bin/activate
pip install -r requirements.txt

export CORE_API_URL=https://api.seudominio.com
export TICKETS_API_URL=https://api.seudominio.com
export JWT_SECRET='<o mesmo valor de JWT_SECRET do .env da VPS de aplicação>'

python3 run_load_test.py --lotes 5 --qtd-por-lote 2000 --demanda 1.2
```

`REDIS_HOST`/`REDIS_PASSWORD` são opcionais — sem eles, o script só avisa que não conseguiu
conferir o Redis diretamente e segue em frente (o Redis não fica exposto fora da VPS de propósito).

**Rode isso só quando NÃO houver cliente real comprando ao vivo.** É o teste certo pra fazer
logo depois do deploy, antes de anunciar a venda de um evento de verdade — não durante.

## Rodando de mais de uma máquina ao mesmo tempo

Pra somar a carga de duas (ou mais) máquinas contra o mesmo evento/lote, sem cada uma criar o
seu próprio: rode o comando normal numa máquina (a "criadora"). Ela imprime um comando pronto,
tipo:

```
python3 run_load_test.py --event-id <uuid> --ticket-type-id <uuid> --n-requests 4000 --start-em 1234567890
```

Copie esse comando (com as mesmas variáveis de ambiente `CORE_API_URL`/`TICKETS_API_URL`/
`JWT_SECRET`) pra outra(s) máquina(s) e rode antes do horário (`--start-em`, em epoch/unix time)
chegar — cada máquina espera sozinha até esse instante exato (não precisa as máquinas se
enxergarem entre si, só os relógios estarem razoavelmente sincronizados, o que já é o padrão via
NTP). `--espera-inicio` (default 90s) controla quanto tempo você tem pra copiar o comando antes
do disparo.

Quem **cria** o evento é quem cancela no final — as execuções que só anexam (`--event-id`) não
tentam cancelar (não têm a conta de produtor pra isso).

### Parâmetros

| Flag | Default | O que ajusta |
|---|---|---|
| `--lotes` | 5 | quantos lotes sequenciais o evento de teste tem |
| `--qtd-por-lote` | 2000 | estoque de cada lote |
| `--demanda` | 1.2 | multiplicador sobre o estoque total (1.2 = 20% mais gente que ingresso — cenário realista de evento concorrido) |
| `--min-qtd` / `--max-qtd` | 1 / 3 | quantidade de ingressos por reserva (varia por pessoa, como na vida real) |
| `--max-concorrencia` | 1000 | reservas disparadas ao mesmo tempo por onda — baixe (ex: 200-300) se sua máquina der `RuntimeError: can't start new thread` ou `OSError: Too many open files` |
| `--manter-evento` | (desligado) | não cancela o evento de teste no final, pra você inspecionar |
| `--n-requests` | (calculado por `--demanda`) | quantas reservas ESTA máquina dispara — pra dividir carga entre várias máquinas |
| `--espera-inicio` | 90 | segundos até o disparo (só quando este comando CRIA o evento) — tempo pra copiar o comando impresso pra outra(s) máquina(s) |
| `--start-em` | (impresso pelo comando criador) | horário exato de disparo, em epoch/unix time |
| `--event-id` / `--ticket-type-id` | (nenhum) | anexa a um evento já criado por outra execução, em vez de criar um novo |

Pra simular o "evento de 10 mil vagas" que você mencionou: `--lotes 5 --qtd-por-lote 2000` (5×2000=10000) com `--demanda 1.3` ou mais, se quiser simular bastante gente disputando.

### Por que tokens forjados, e não 10 mil cadastros de verdade?

O `tickets-api` não tem banco de dados (é só Redis, de propósito, pra ser rápido) — ele confia
cegamente na assinatura do token JWT (o mesmo segredo `JWT_SECRET` do `core-api`) e nunca checa
se aquele usuário existe de verdade. Isso é uma característica da arquitetura, não uma falha de
segurança do teste: qualquer token assinado com o segredo certo é válido pra ele. Usamos isso a
nosso favor — geramos milhares de tokens válidos instantaneamente, sem precisar rodar bcrypt
(propositalmente lento) milhares de vezes. É a forma **realista** de simular volume, já que na
hora do drop de verdade seus compradores já estão logados e só clicando "comprar", não
cadastrando conta.

## Como interpretar o resultado

- **200**: reserva confirmada.
- **409**: perdeu a corrida — o lote que essa pessoa tentou já tinha acabado no exato momento.
- **404**: chegou depois que **todos** os lotes já tinham esgotado (nem lote pra tentar existe mais).
- Se `200 + 409 + 404` bater com o total de tentativas e nenhum "erro de conexão/5xx" aparecer,
  o sistema aguentou a rajada sem cair — só resta olhar a latência (quanto tempo cada um esperou).
- No fim, o script mostra o estoque restante de cada lote direto do Redis. `None` significa "lote
  esgotado e já retirado" OU "lote nunca chegou a ativar" (só ativa quando o anterior esgota) —
  não é erro, é o estado normal depois que a demanda passa por um lote.

## Sobre a thread pool do `tickets-api` (e o que NÃO fazer)

Durante os testes locais, tentamos aumentar `server.tomcat.threads.max` (o número de requisições
que o `tickets-api` processa ao mesmo tempo) de 200 (padrão do Spring) pra 800, esperando mais
capacidade. **Piorou** — menos reservas confirmadas, latência maior. A explicação mais provável:
o cliente Redis (Lettuce) usa, por padrão, **uma única conexão compartilhada** com o Redis pra
tudo, não importa quantas threads a aplicação tenha. Pense numa via única de pedágio: colocar
mais carros (threads) tentando passar não faz a via ficar mais larga — só faz mais carro
esperando na mesma fila, e com mais gente empurrando ao mesmo tempo, a fila fica mais confusa e
mais lenta, não mais rápida.

Adicionamos a dependência `commons-pool2` ao projeto e as propriedades de pool do Lettuce em
`tickets-api/application.properties` — **desligadas por padrão** (`REDIS_LETTUCE_POOL_ENABLED=false`),
exatamente pra não mudar o comportamento hoje validado. Isso te dá a opção de testar, na VPS
real, ligando o pool (mais "vias de pedágio" de verdade, não só mais carros) via variável de
ambiente, sem precisar de código novo:

```bash
export REDIS_LETTUCE_POOL_ENABLED=true
export REDIS_LETTUCE_POOL_MAX_ACTIVE=200   # ajuste conforme o teste
```

**Procedimento recomendado, nessa ordem, sempre comparando com este mesmo script:**
1. Rode o teste de carga com a configuração padrão (sem mexer em nada) — anote os números.
2. Só se os números não forem suficientes pro tamanho de evento que você espera, ligue o pool
   (`REDIS_LETTUCE_POOL_ENABLED=true`) e rode de novo — compare.
3. Só depois disso, se ainda precisar de mais, considere aumentar `TOMCAT_MAX_THREADS` — mas
   sempre depois do pool estar dimensionado, nunca sozinho (foi exatamente essa combinação errada
   que piorou o resultado no teste local).

Em teste real na VPS (60 mil vagas, ~1800 reservas simultâneas somando 2 máquinas), foi
exatamente essa sequência que apareceu: ligar o pool derrubou drasticamente os erros de um lado,
mas sobrou volume de erro `502`/conexão fechada do outro — sinal de que o próximo teto é mesmo o
`TOMCAT_MAX_THREADS` padrão (200), agora que o Redis não é mais o gargalo.

**Antes de subir `TOMCAT_MAX_THREADS` às cegas**, rode `nproc` e `free -h` na VPS pra saber quantos
núcleos/RAM tem de verdade (mais thread do que núcleo só troca contexto sem ganhar nada), e deixe
`docker stats` aberto em outra aba durante o próximo teste — se a CPU do `tickets-api` já estiver
em ~100% quando o erro aparece, o teto é a própria VPS (não adianta subir thread, precisa de mais
CPU); se sobrar CPU e o erro mesmo assim aparecer, aí sim é fila de thread do Tomcat, e subir
`TOMCAT_MAX_THREADS` deve ajudar de verdade.

Os números certos (quantas threads, quantas conexões) dependem do tamanho real da VPS (CPU,
memória) — não existe um valor universal, por isso a recomendação é sempre testar com este
script na própria VPS antes de confiar em qualquer número.
