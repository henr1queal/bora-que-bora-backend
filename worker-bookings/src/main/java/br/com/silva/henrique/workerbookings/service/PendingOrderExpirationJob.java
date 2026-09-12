package br.com.silva.henrique.workerbookings.service;

import br.com.silva.henrique.workerbookings.domain.Order;
import br.com.silva.henrique.workerbookings.domain.OrderRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

/**
 * Rede de segurança — o caminho normal é o webhook CHECKOUT_EXPIRED da Asaas expirar o pedido. Esse job
 * existe pro caso desse webhook nunca chegar (falha de rede, Asaas fora do ar, etc.): sem isso, o pedido
 * ficaria PENDING pra sempre e o estoque reservado nunca voltaria.
 */
@Component
public class PendingOrderExpirationJob {

    private static final Logger log = LoggerFactory.getLogger(PendingOrderExpirationJob.class);

    private final OrderRepository orderRepository;
    private final OrderFailedProducer orderFailedProducer;
    private final long timeoutMinutes;

    public PendingOrderExpirationJob(OrderRepository orderRepository, OrderFailedProducer orderFailedProducer,
                                      @Value("${order.pending-expiration.timeout-minutes}") long timeoutMinutes) {
        this.orderRepository = orderRepository;
        this.orderFailedProducer = orderFailedProducer;
        this.timeoutMinutes = timeoutMinutes;
    }

    @Scheduled(fixedDelayString = "${order.pending-expiration.check-interval-ms}")
    public void expireStuckPendingOrders() {
        Instant cutoff = Instant.now().minus(timeoutMinutes, ChronoUnit.MINUTES);
        List<Order> stuck = orderRepository.findByStatusAndCreatedAtBefore("PENDING", cutoff);

        for (Order order : stuck) {
            // update condicional: se o webhook confirmou o pagamento bem nesse instante, não mexe
            if (orderRepository.markFailedIfPending(order.getAsaasCheckoutId()) == 0) {
                continue;
            }
            orderFailedProducer.publish(order.getId(), order.getBatchId(), order.getQuantity());
            log.warn("Pedido {} expirado pela rede de segurança — estava PENDING desde {} (mais de {} min), "
                    + "sem o webhook CHECKOUT_EXPIRED da Asaas ter chegado.", order.getId(), order.getCreatedAt(),
                    timeoutMinutes);
        }
    }
}
