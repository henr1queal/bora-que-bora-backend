package br.com.silva.henrique.workerbookings.service;

import br.com.silva.henrique.workerbookings.domain.BatchStockRepository;
import br.com.silva.henrique.workerbookings.domain.BatchStockView;
import br.com.silva.henrique.workerbookings.domain.Order;
import br.com.silva.henrique.workerbookings.domain.OrderRepository;
import br.com.silva.henrique.workerbookings.payment.PaymentGateway;
import br.com.silva.henrique.workerbookings.payment.PaymentResult;
import br.com.silva.henrique.workerbookings.records.CheckoutMessageDTO;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.UUID;

@Service
public class BookingConsumer {

    private static final Logger log = LoggerFactory.getLogger(BookingConsumer.class);

    private final ObjectMapper objectMapper;
    private final OrderRepository orderRepository;
    private final BatchStockRepository batchStockRepository;
    private final PaymentGateway paymentGateway;
    private final BigDecimal serviceFeePercentage;

    public BookingConsumer(ObjectMapper objectMapper, OrderRepository orderRepository,
                            BatchStockRepository batchStockRepository, PaymentGateway paymentGateway,
                            @Value("${pricing.service-fee-percentage}") BigDecimal serviceFeePercentage) {
        this.objectMapper = objectMapper;
        this.orderRepository = orderRepository;
        this.batchStockRepository = batchStockRepository;
        this.paymentGateway = paymentGateway;
        this.serviceFeePercentage = serviceFeePercentage;
    }

    @KafkaListener(topics = "tickets-checkout", groupId = "booking-group-1")
    @Transactional
    public void consumeMessage(String jsonMessage) {
        CheckoutMessageDTO order = objectMapper.readValue(jsonMessage, CheckoutMessageDTO.class);
        UUID reservationId = UUID.fromString(order.orderRequestId());

        if (orderRepository.findBySourceReservationId(reservationId).isPresent()) {
            log.info("Pedido para reserva {} já processado — ignorando redelivery do Kafka.", reservationId);
            return;
        }

        UUID batchId = UUID.fromString(order.batchId());
        BatchStockView batch = batchStockRepository.findById(batchId).orElseThrow();

        BigDecimal subtotal = batch.getPrice().multiply(BigDecimal.valueOf(order.quantity()));
        BigDecimal serviceFee = subtotal.multiply(serviceFeePercentage)
                .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
        BigDecimal total = subtotal.add(serviceFee);

        UUID orderId = UUID.randomUUID();
        PaymentResult payment = paymentGateway.charge(orderId, total, order.credCardData());

        Order newOrder = new Order(
                reservationId,
                UUID.fromString(order.eventId()),
                UUID.fromString(order.ticketTypeId()),
                batchId,
                UUID.fromString(order.userId()),
                order.quantity(),
                batch.getPrice(),
                subtotal,
                serviceFee,
                total,
                payment.success() ? "PAID" : "FAILED",
                payment.reference());

        orderRepository.save(newOrder);

        if (payment.success()) {
            batchStockRepository.decrementAvailable(batchId, order.quantity());
        }

        log.info("Pedido {} processado com status {} (reserva {}).", newOrder.getId(), newOrder.getStatus(), reservationId);
    }
}
