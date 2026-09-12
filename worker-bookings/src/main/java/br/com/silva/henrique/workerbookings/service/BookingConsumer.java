package br.com.silva.henrique.workerbookings.service;

import br.com.silva.henrique.workerbookings.domain.BatchStockRepository;
import br.com.silva.henrique.workerbookings.domain.BatchStockView;
import br.com.silva.henrique.workerbookings.domain.CompanyWalletRepository;
import br.com.silva.henrique.workerbookings.domain.EventCompanyRepository;
import br.com.silva.henrique.workerbookings.domain.EventCompanyView;
import br.com.silva.henrique.workerbookings.domain.Order;
import br.com.silva.henrique.workerbookings.domain.OrderRepository;
import br.com.silva.henrique.workerbookings.payment.BuyerData;
import br.com.silva.henrique.workerbookings.payment.CheckoutSession;
import br.com.silva.henrique.workerbookings.payment.PaymentGateway;
import br.com.silva.henrique.workerbookings.records.CheckoutMessageDTO;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.UUID;

/**
 * Migrado de Kafka pra Redis Streams na Fase 4 — assinado por stream.StreamSubscriptions.
 * Não se auto-assina via @PostConstruct: isso capturaria "this" antes do proxy de @Transactional
 * existir (o método abaixo depende dele) e a transação seria ignorada silenciosamente.
 */
@Service
public class BookingConsumer {

    public static final String STREAM = "stream:tickets-checkout";
    public static final String GROUP = "booking-group-1";

    private static final Logger log = LoggerFactory.getLogger(BookingConsumer.class);

    private final ObjectMapper objectMapper;
    private final OrderRepository orderRepository;
    private final BatchStockRepository batchStockRepository;
    private final EventCompanyRepository eventCompanyRepository;
    private final CompanyWalletRepository companyWalletRepository;
    private final PaymentGateway paymentGateway;
    private final OrderFailedProducer orderFailedProducer;
    private final BigDecimal serviceFeePercentage;

    public BookingConsumer(ObjectMapper objectMapper, OrderRepository orderRepository,
                            BatchStockRepository batchStockRepository, EventCompanyRepository eventCompanyRepository,
                            CompanyWalletRepository companyWalletRepository, PaymentGateway paymentGateway,
                            OrderFailedProducer orderFailedProducer,
                            @Value("${pricing.service-fee-percentage}") BigDecimal serviceFeePercentage) {
        this.objectMapper = objectMapper;
        this.orderRepository = orderRepository;
        this.batchStockRepository = batchStockRepository;
        this.eventCompanyRepository = eventCompanyRepository;
        this.companyWalletRepository = companyWalletRepository;
        this.paymentGateway = paymentGateway;
        this.orderFailedProducer = orderFailedProducer;
        this.serviceFeePercentage = serviceFeePercentage;
    }

    @Transactional
    public void consumeMessage(String jsonMessage) {
        CheckoutMessageDTO message = objectMapper.readValue(jsonMessage, CheckoutMessageDTO.class);
        UUID reservationId = UUID.fromString(message.orderRequestId());

        if (orderRepository.findBySourceReservationId(reservationId).isPresent()) {
            log.info("Pedido para reserva {} já processado — ignorando reentrega.", reservationId);
            return;
        }

        UUID eventId = UUID.fromString(message.eventId());
        UUID batchId = UUID.fromString(message.batchId());
        BatchStockView batch = batchStockRepository.findById(batchId).orElseThrow();

        BigDecimal subtotal = batch.getPrice().multiply(BigDecimal.valueOf(message.quantity()));
        BigDecimal serviceFee = subtotal.multiply(serviceFeePercentage)
                .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
        BigDecimal total = subtotal.add(serviceFee);

        EventCompanyView event = eventCompanyRepository.findById(eventId).orElse(null);
        String producerWalletId = resolveProducerWalletId(event);
        String description = message.quantity() + "x ingresso — " + (event != null ? event.getName() : "evento");
        String holderNamesJson = objectMapper.writeValueAsString(message.holderNames());

        Order newOrder;
        if (producerWalletId == null) {
            log.error("Evento {} sem walletId de pagamento vinculado — pedido da reserva {} não pode ser cobrado.",
                    eventId, reservationId);
            newOrder = failedOrder(reservationId, eventId, batchId, message, batch.getPrice(), subtotal, serviceFee,
                    total, holderNamesJson);
        } else {
            BuyerData buyer = new BuyerData(message.buyerName(), message.buyerEmail(), message.buyerCpfCnpj(),
                    message.buyerPhone(), message.buyerAddress(), message.buyerAddressNumber(),
                    message.buyerPostalCode(), message.buyerProvince());
            try {
                CheckoutSession session = paymentGateway.createCheckout(UUID.randomUUID(), total, subtotal,
                        producerWalletId, buyer, description);
                newOrder = new Order(reservationId, eventId, UUID.fromString(message.ticketTypeId()), batchId,
                        UUID.fromString(message.userId()), message.quantity(), batch.getPrice(), subtotal, serviceFee,
                        total, "PENDING", session.checkoutId(), session.paymentUrl(), message.buyerCpfCnpj(),
                        holderNamesJson);
            } catch (RuntimeException ex) {
                log.error("Falha ao criar checkout na Asaas para a reserva {} (evento {}, lote {}, quantidade {}): {}",
                        reservationId, eventId, batchId, message.quantity(), ex.getMessage(), ex);
                newOrder = failedOrder(reservationId, eventId, batchId, message, batch.getPrice(), subtotal, serviceFee,
                        total, holderNamesJson);
            }
        }

        orderRepository.save(newOrder);
        log.info("Pedido {} criado com status {} (reserva {}).", newOrder.getId(), newOrder.getStatus(), reservationId);

        if ("FAILED".equals(newOrder.getStatus())) {
            orderFailedProducer.publish(newOrder.getId(), batchId, message.quantity());
        }
    }

    /**
     * Pedido sem cobrança gerada (sem walletId vinculado, ou falha ao criar o checkout na Asaas) — nasce
     * FAILED, sem checkoutId/paymentUrl, para ficar visível pro comprador em vez de a mensagem Kafka
     * simplesmente ser descartada depois das retentativas.
     */
    private Order failedOrder(UUID reservationId, UUID eventId, UUID batchId, CheckoutMessageDTO message,
                               BigDecimal unitPrice, BigDecimal subtotal, BigDecimal serviceFee, BigDecimal total,
                               String holderNamesJson) {
        return new Order(reservationId, eventId, UUID.fromString(message.ticketTypeId()), batchId,
                UUID.fromString(message.userId()), message.quantity(), unitPrice, subtotal, serviceFee,
                total, "FAILED", null, null, message.buyerCpfCnpj(), holderNamesJson);
    }

    private String resolveProducerWalletId(EventCompanyView event) {
        if (event == null) {
            return null;
        }
        return companyWalletRepository.findById(event.getCompanyId())
                .map(company -> company.getAsaasWalletId())
                .orElse(null);
    }
}
