package com.silva.henrique.tickets_api.service;

import com.silva.henrique.tickets_api.records.BatchSoldOutEventDTO;
import com.silva.henrique.tickets_api.records.CheckoutMessageDTO;
import com.silva.henrique.tickets_api.records.CheckoutRequestDTO;
import com.silva.henrique.tickets_api.records.ReservationRequestDTO;
import com.silva.henrique.tickets_api.records.ReservationResponseDTO;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class ReservationService {

    private static final Logger log = LoggerFactory.getLogger(ReservationService.class);
    private static final String RESERVATION_KEY_PREFIX = "reservation:";

    private final StringRedisTemplate redisTemplate;
    private final RedisScript<List> reserveScript;
    private final RedisScript<Long> releaseExpiredReservationScript;
    private final RedisScript<Long> releaseStockScript;
    private final CheckoutProducer checkoutProducer;
    private final long holdMinutes;

    public ReservationService(StringRedisTemplate redisTemplate,
                               RedisScript<List> reserveScript,
                               RedisScript<Long> releaseExpiredReservationScript,
                               RedisScript<Long> releaseStockScript,
                               CheckoutProducer checkoutProducer,
                               @Value("${reservation.hold-minutes}") long holdMinutes) {
        this.redisTemplate = redisTemplate;
        this.reserveScript = reserveScript;
        this.releaseExpiredReservationScript = releaseExpiredReservationScript;
        this.releaseStockScript = releaseStockScript;
        this.checkoutProducer = checkoutProducer;
        this.holdMinutes = holdMinutes;
    }

    @SuppressWarnings("unchecked")
    public ReservationResponseDTO reserve(ReservationRequestDTO request, UUID userId) {
        String activeBatchKey = "ticketType:" + request.ticketTypeId() + ":activeBatch";

        List<String> result = redisTemplate.execute(reserveScript, List.of(activeBatchKey),
                String.valueOf(request.quantity()));

        if (result == null || result.isEmpty()) {
            throw new IllegalStateException("Resposta inesperada do Redis ao reservar.");
        }

        int code = Integer.parseInt(result.get(0));
        if (code == -3) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Nenhum lote ativo para este tipo de ingresso.");
        }
        if (code == -2) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Lote indisponível, tente novamente.");
        }
        if (code == -1) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Estoque insuficiente.");
        }

        int remaining = code;
        String batchId = result.get(1);
        String reservationId = UUID.randomUUID().toString();
        Instant expiresAt = Instant.now().plus(holdMinutes, ChronoUnit.MINUTES);

        Map<String, String> hold = new HashMap<>();
        hold.put("batchId", batchId);
        hold.put("ticketTypeId", request.ticketTypeId());
        hold.put("eventId", request.eventId());
        hold.put("quantity", String.valueOf(request.quantity()));
        hold.put("userId", userId.toString());
        hold.put("expiresAt", String.valueOf(expiresAt.toEpochMilli()));
        hold.put("status", "HELD");

        // Investigação de uma divergência real e persistente de estoque Redis↔Postgres (menos no Redis
        // do que o esperado, sem nenhum pedido PENDING associado): hipótese é que essa segunda chamada
        // (não-atômica com o reserveScript acima) falhe às vezes DEPOIS do estoque já ter sido
        // decrementado — nesse caso o estoque some pra sempre, porque não existe chave reservation:*
        // pro sweeper devolver, e o cliente nunca chega a receber esse reservationId. Log só de
        // visibilidade, sem mudar comportamento.
        try {
            redisTemplate.opsForHash().putAll(RESERVATION_KEY_PREFIX + reservationId, hold);
        } catch (RuntimeException e) {
            log.error("FALHA ao registrar hold da reserva {} após decrementar {} unidade(s) do lote {} — "
                    + "estoque pode ter ficado órfão no Redis (sem chave reservation:* pra ser liberada "
                    + "pelo sweeper).", reservationId, request.quantity(), batchId, e);
            throw e;
        }

        if (remaining == 0) {
            checkoutProducer.sendBatchSoldOut(new BatchSoldOutEventDTO(batchId, request.ticketTypeId(), request.eventId()));
        }

        return new ReservationResponseDTO(reservationId, batchId, request.quantity(), expiresAt);
    }

    public void checkout(CheckoutRequestDTO request, UUID userId) {
        String key = RESERVATION_KEY_PREFIX + request.reservationId();
        Map<Object, Object> hold = redisTemplate.opsForHash().entries(key);

        if (hold.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.GONE, "Reserva expirada ou inexistente.");
        }

        if (!userId.toString().equals(hold.get("userId"))) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Esta reserva não pertence a este usuário.");
        }

        int quantity = Integer.parseInt((String) hold.get("quantity"));
        if (request.holderNames().size() != quantity) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Informe o nome de quem vai usar cada um dos " + quantity + " ingresso(s) desta reserva.");
        }

        CheckoutMessageDTO message = new CheckoutMessageDTO(
                request.reservationId(),
                (String) hold.get("eventId"),
                (String) hold.get("ticketTypeId"),
                (String) hold.get("batchId"),
                Integer.valueOf((String) hold.get("quantity")),
                userId.toString(),
                request.buyerName(),
                request.buyerEmail(),
                request.buyerCpfCnpj(),
                request.buyerPhone(),
                request.buyerAddress(),
                request.buyerAddressNumber(),
                request.buyerPostalCode(),
                request.buyerProvince(),
                request.holderNames(),
                request.couponCode(),
                request.referrerCode());

        checkoutProducer.sendOrderToQueue((String) hold.get("eventId"), message);

        // só apaga o hold depois do publish confirmado no stream — se falhasse, o hold ficaria e o sweeper devolveria o estoque
        redisTemplate.delete(key);
    }

    /** Usado pelo sweeper — libera o estoque de um hold expirado. Idempotente/atômico via Lua. */
    public boolean releaseIfExpired(String reservationKey) {
        Long released = redisTemplate.execute(releaseExpiredReservationScript, List.of(reservationKey));
        return released != null && released == 1L;
    }

    /**
     * Devolve ao Redis o estoque de um pedido que não resultou em venda (pagamento falhou/expirou, ou
     * evento cancelado com o pedido ainda PENDING) — chamado pelo StockReleaseConsumer, depois que o
     * checkout já apagou o hold original. Idempotente por orderId: reentrega do Kafka não libera duas vezes.
     */
    public boolean releaseStock(String orderId, String batchId, int quantity) {
        String availableKey = "batch:" + batchId + ":available";
        String releasedMarkerKey = "order:" + orderId + ":stockReleased";
        Long released = redisTemplate.execute(releaseStockScript, List.of(availableKey, releasedMarkerKey),
                String.valueOf(quantity));
        return released != null && released == 1L;
    }
}
