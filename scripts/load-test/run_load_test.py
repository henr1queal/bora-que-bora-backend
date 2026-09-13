#!/usr/bin/env python3
"""
Teste de carga/estresse do fluxo de reserva (POST /tickets/booking) — simula um "drop" de alta
demanda: N compradores distintos, todos batendo no mesmo instante, contra um evento com vários
lotes (a virada de lote acontece de verdade, sob carga real).

Cria um evento de teste de verdade (DRAFT, nunca fica público) via as APIs reais do core-api,
gera tokens JWT válidos SEM passar por /auth/register (assinados com o mesmo JWT_SECRET da
aplicação) — é a única forma prática de simular milhares de compradores distintos sem esperar
milhares de cadastros reais (bcrypt é propositalmente lento).

USO (de preferência de FORA da VPS — do seu computador, por exemplo — pra testar o caminho real
que um comprador percorre, Cloudflare incluso; rodar de dentro da VPS testa só o atalho local):

    python3 -m venv venv && source venv/bin/activate
    pip install -r requirements.txt
    export CORE_API_URL=https://api.seudominio.com
    export TICKETS_API_URL=https://api.seudominio.com
    export JWT_SECRET='<mesmo valor do .env da aplicação>'
    python3 run_load_test.py --lotes 5 --qtd-por-lote 2000 --demanda 1.2

Se der "RuntimeError: can't start new thread", sua máquina não aguenta tantas threads
simultâneas — baixe --max-concorrencia (default 1000; tente 200-300 se persistir).

IMPORTANTE: roda contra o ambiente que você apontar. Rode isso ANTES de anunciar vendas de
verdade pro público — não durante um evento real com clientes de verdade comprando.
"""
import argparse
import json
import os
import random
import string
import sys
import threading
import time
import uuid
from concurrent.futures import ThreadPoolExecutor, as_completed

import jwt as pyjwt
import requests

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from redis_mini_client import MiniRedis


def env_or_fail(name):
    value = os.environ.get(name)
    if not value:
        print(f"ERRO: defina a variável de ambiente {name} antes de rodar.", file=sys.stderr)
        sys.exit(1)
    return value


def rand_str(n=8):
    return "".join(random.choices(string.ascii_lowercase + string.digits, k=n))


def register(core_url, email, name):
    r = requests.post(f"{core_url}/auth/register",
                       json={"name": name, "email": email, "password": "Senha123!forte"})
    if r.status_code >= 300:
        print(f"Falha ao registrar {email}: {r.status_code} {r.text}", file=sys.stderr)
        sys.exit(1)
    return r.json(), r.cookies.get("accessToken")


def setup_event(core_url, n_lotes, qty_per_lote):
    """Cria produtor + empresa + evento + tipo de ingresso + N lotes sequenciais (só o 1º ativa)."""
    _, producer_token = register(core_url, f"loadtest-produtor-{rand_str()}@example.invalid",
                                  "Produtor Teste de Carga")
    h = {"Authorization": f"Bearer {producer_token}"}

    requests.post(f"{core_url}/companies", json={
        "name": "Produtora Teste de Carga", "document": "", "contactEmail": "loadtest@example.invalid",
        "contactPhone": "82999990000", "about": "",
    }, headers=h)

    event = requests.post(f"{core_url}/events", json={
        "name": f"[TESTE DE CARGA] {rand_str(6)}",
        "description": "<p>Evento gerado por run_load_test.py — pode ser cancelado/ignorado.</p>",
        "state": "AL", "city": "Maceió", "street": "Rua de Teste",
        "startsAt": "2030-01-01T22:00:00Z",
    }, headers=h).json()

    ticket_type = requests.post(f"{core_url}/events/{event['id']}/ticket-types", json={
        "name": "Ingresso", "displayOrder": 0,
    }, headers=h).json()

    batch_ids = []
    for seq in range(1, n_lotes + 1):
        b = requests.post(f"{core_url}/ticket-types/{ticket_type['id']}/batches", json={
            "name": f"Lote {seq}", "price": f"{50 + seq * 10}.00",
            "quantityTotal": qty_per_lote, "sequence": seq,
        }, headers=h).json()
        batch_ids.append(b["id"])

    return event["id"], ticket_type["id"], batch_ids, producer_token


def forge_tokens(jwt_secret, n, min_qty, max_qty):
    now = int(time.time())
    tokens = []
    for _ in range(n):
        payload = {"sub": str(uuid.uuid4()), "email": f"{rand_str()}@example.invalid",
                   "role": "USER", "iat": now, "exp": now + 900}
        qty = random.choices(range(min_qty, max_qty + 1),
                              weights=[3, 2, 1, 1][:max_qty - min_qty + 1] or [1])[0]
        tokens.append((pyjwt.encode(payload, jwt_secret, algorithm="HS256"), qty))
    return tokens


def _make_session(pool_size):
    """
    Sessão compartilhada com pool de conexão do tamanho exato da onda, e pool_block=True — sem
    isso, cada requests.post() abriria uma conexão nova (handshake TLS incluso) e o urllib3 deixa
    abrir MAIS conexões que o pool quando ele já está cheio (só não guarda as excedentes pra
    reuso) — foi exatamente isso que estourou o limite de arquivos abertos do SO numa máquina com
    ulimit mais baixo. Com pool_block=True, o pool nunca abre mais que pool_size de uma vez.
    """
    session = requests.Session()
    adapter = requests.adapters.HTTPAdapter(pool_connections=1, pool_maxsize=pool_size, pool_block=True)
    session.mount("http://", adapter)
    session.mount("https://", adapter)
    return session


def _book(session, tickets_url, event_id, ticket_type_id, barrier, token, qty):
    barrier.wait()
    t0 = time.perf_counter()
    try:
        r = session.post(f"{tickets_url}/tickets/booking",
                          json={"eventId": event_id, "ticketTypeId": ticket_type_id, "quantity": qty},
                          headers={"Authorization": f"Bearer {token}"}, timeout=30)
        return (r.status_code, r.text[:150], (time.perf_counter() - t0) * 1000)
    except Exception as e:
        return (-1, str(e), (time.perf_counter() - t0) * 1000)


def run_burst(tickets_url, event_id, ticket_type_id, tokens, max_concurrency):
    """
    Dispara em "ondas" de até max_concurrency threads — dentro de cada onda, todo mundo é
    sincronizado por um Barrier (sai exatamente junto); entre ondas, não há sincronização (a
    próxima começa assim que a anterior termina). Isso evita estourar o limite de threads do SO
    (cada máquina tem um teto diferente) sem perder o essencial do teste: uma rajada bem
    concentrada no tempo, não uma fila espaçada.
    """
    threading.stack_size(512 * 1024)
    session = _make_session(max_concurrency)
    results = []
    wall_t0 = time.perf_counter()
    n_waves = -(-len(tokens) // max_concurrency)  # ceil division
    print(f"\nDisparando {len(tokens)} reservas em {n_waves} onda(s) de até {max_concurrency} "
          f"(cada onda sai toda junta; entre ondas não há sincronização)...")

    for i in range(0, len(tokens), max_concurrency):
        wave = tokens[i:i + max_concurrency]
        barrier = threading.Barrier(len(wave))
        with ThreadPoolExecutor(max_workers=len(wave)) as pool:
            futures = [pool.submit(_book, session, tickets_url, event_id, ticket_type_id, barrier, tok, qty)
                       for tok, qty in wave]
            for fut in as_completed(futures):
                results.append(fut.result())
        print(f"  onda {i // max_concurrency + 1}: {len(wave)} reservas ({len(results)}/{len(tokens)} no total)")

    wall_elapsed = time.perf_counter() - wall_t0
    return results, wall_elapsed


def report(results, wall_elapsed, total_stock, stock_is_known=True):
    by_status = {}
    for status, body, elapsed in results:
        by_status.setdefault(status, []).append((body, elapsed))

    print(f"\nTempo total de parede: {wall_elapsed:.1f}s")
    print(f"Total de tentativas: {len(results)}")
    for status, items in sorted(by_status.items(), key=lambda kv: str(kv[0])):
        lats = sorted(e for _, e in items)
        p50, p95, p99 = lats[len(lats)//2], lats[int(len(lats)*0.95)], lats[int(len(lats)*0.99)]
        print(f"\n--- status {status} ({len(items)}x) — latência p50/p95/p99/max: "
              f"{p50:.0f}ms / {p95:.0f}ms / {p99:.0f}ms / {max(lats):.0f}ms ---")
        print("  exemplo:", items[0][0])

    successes = len(by_status.get(200, []))
    if stock_is_known:
        print(f"\n=== {successes} reservas confirmadas (estoque total ofertado: {total_stock}) ===")
    else:
        print(f"\n=== {successes} reservas confirmadas por ESTA execução (estoque total do evento "
              f"desconhecido aqui — quem criou o evento sabe o total real; some com o resultado de lá) ===")
    errors = [s for s in by_status if isinstance(s, int) and (s == -1 or s >= 500)]
    if errors:
        print(f"\n*** ATENÇÃO: {sum(len(by_status[s]) for s in errors)} erros de conexão/servidor "
              f"(status {errors}) — investigar antes de considerar o teste limpo. ***")
    else:
        print("\nNenhum erro de conexão/timeout/5xx — o sistema respondeu a todas as tentativas.")


def wait_until(start_epoch):
    """Espera até o instante combinado — é assim que duas (ou mais) máquinas disparam juntas: um
    Barrier só sincroniza threads na MESMA máquina, então entre máquinas o combinado é um horário
    absoluto (relógio do sistema, sincronizado por NTP na prática — erro de 1-2s é irrelevante aqui)."""
    delta = start_epoch - time.time()
    if delta <= 0:
        print(f"\nAVISO: o horário combinado ({time.ctime(start_epoch)}) já passou — disparando agora.")
        return
    print(f"\nAguardando até {time.ctime(start_epoch)} ({delta:.0f}s a partir de agora)...")
    time.sleep(delta)


def check_redis_leftover(redis_host, redis_port, redis_password, batch_ids):
    try:
        r = MiniRedis(redis_host, redis_port, redis_password)
        print("\nEstoque restante no Redis por lote (0/None = esgotado ou já retirado):")
        for bid in batch_ids:
            val = r.get(f"batch:{bid}:available")
            print(f"  {bid}: {val}")
        r.close()
    except Exception as e:
        print(f"\n(não foi possível checar o Redis diretamente: {e})")


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--lotes", type=int, default=5, help="quantidade de lotes sequenciais (default 5)")
    parser.add_argument("--qtd-por-lote", type=int, default=2000, help="estoque de cada lote (default 2000)")
    parser.add_argument("--demanda", type=float, default=1.2,
                        help="multiplicador de demanda sobre o estoque total (1.2 = 20%% a mais que o total)")
    parser.add_argument("--min-qtd", type=int, default=1, help="menor quantidade por reserva (default 1)")
    parser.add_argument("--max-qtd", type=int, default=3, help="maior quantidade por reserva (default 3)")
    parser.add_argument("--max-concorrencia", type=int, default=1000,
                        help="máximo de reservas disparadas ao mesmo tempo numa única onda (default 1000 — "
                             "baixe esse número se sua máquina der 'RuntimeError: can't start new thread')")
    parser.add_argument("--manter-evento", action="store_true",
                        help="não cancela o evento de teste no final (default: cancela)")
    parser.add_argument("--n-requests", type=int, default=None,
                        help="quantas reservas ESTA máquina dispara — sobrepõe o cálculo por --demanda "
                             "(útil pra dividir a carga entre várias máquinas apontando pro mesmo evento)")
    parser.add_argument("--espera-inicio", type=int, default=90,
                        help="segundos até o disparo, contados a partir de agora (default 90) — só usado "
                             "quando este comando CRIA o evento; dá tempo de copiar o comando impresso pra "
                             "outra(s) máquina(s) antes do horário combinado chegar")
    parser.add_argument("--start-em", type=int, default=None,
                        help="horário exato de disparo, em epoch/unix time (segundos) — use o valor impresso "
                             "pelo comando que criou o evento, pra disparar junto com ele")
    parser.add_argument("--event-id", default=None,
                        help="anexa a um evento de teste JÁ CRIADO por outra execução, em vez de criar um novo "
                             "— use junto com --ticket-type-id e --n-requests (o comando impresso já monta isso)")
    parser.add_argument("--ticket-type-id", default=None, help="usado junto com --event-id")
    args = parser.parse_args()

    core_url = env_or_fail("CORE_API_URL").rstrip("/")
    tickets_url = env_or_fail("TICKETS_API_URL").rstrip("/")
    jwt_secret = env_or_fail("JWT_SECRET")
    redis_host = os.environ.get("REDIS_HOST", "localhost")
    redis_port = int(os.environ.get("REDIS_PORT", "6379"))
    redis_password = os.environ.get("REDIS_PASSWORD")

    print(f"Alvo: core_api={core_url} tickets_api={tickets_url}")
    print("Isso cria (ou usa) um evento de teste real e reservas de verdade contra esse alvo.")
    print("Prossiga só se este NÃO for um ambiente com clientes reais comprando agora.\n")

    total_stock = args.lotes * args.qtd_por_lote
    n_requests = args.n_requests if args.n_requests is not None else int(total_stock * args.demanda)
    producer_token = None

    if args.event_id:
        # Modo "anexar" — outra execução já criou o evento; só dispara reservas contra ele.
        if not args.ticket_type_id:
            print("ERRO: --event-id exige também --ticket-type-id.", file=sys.stderr)
            sys.exit(1)
        event_id, ticket_type_id = args.event_id, args.ticket_type_id
        batch_ids = []  # não temos os IDs de lote aqui — a checagem de Redis é opcional mesmo
        print(f"Anexando ao evento existente {event_id} (sem criar nada novo).")
    else:
        print(f"Criando evento com {args.lotes} lote(s) de {args.qtd_por_lote} (estoque total {total_stock})...")
        event_id, ticket_type_id, batch_ids, producer_token = setup_event(core_url, args.lotes, args.qtd_por_lote)
        print(f"  eventId={event_id}")

        start_em = args.start_em or int(time.time() + args.espera_inicio)
        print(f"\nPra disparar de OUTRA máquina ao mesmo tempo, rode lá (ajustando --n-requests como quiser):")
        print(f"  CORE_API_URL={core_url} TICKETS_API_URL={tickets_url} JWT_SECRET=... \\\n"
              f"  python3 run_load_test.py --event-id {event_id} --ticket-type-id {ticket_type_id} \\\n"
              f"    --n-requests {n_requests} --start-em {start_em}")
        args.start_em = start_em

    if args.start_em is not None:
        wait_until(args.start_em)

    print(f"\nGerando {n_requests} tokens forjados (quantidade {args.min_qtd}-{args.max_qtd} por reserva)...")
    tokens = forge_tokens(jwt_secret, n_requests, args.min_qtd, args.max_qtd)

    results, wall_elapsed = run_burst(tickets_url, event_id, ticket_type_id, tokens, args.max_concorrencia)
    report(results, wall_elapsed, total_stock, stock_is_known=(args.event_id is None))
    if batch_ids:
        check_redis_leftover(redis_host, redis_port, redis_password, batch_ids)

    if producer_token is None:
        print(f"\nEste comando anexou a um evento criado por outra execução — quem criou é quem cancela.")
    elif not args.manter_evento:
        requests.post(f"{core_url}/events/{event_id}/cancel",
                      headers={"Authorization": f"Bearer {producer_token}"})
        print(f"\nEvento de teste {event_id} cancelado.")
    else:
        print(f"\nEvento de teste {event_id} mantido (--manter-evento) — cancele manualmente quando terminar.")


if __name__ == "__main__":
    main()
