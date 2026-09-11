package br.com.silva.henrique.workerbookings.service;

import br.com.silva.henrique.workerbookings.domain.BatchStockRepository;
import br.com.silva.henrique.workerbookings.domain.BatchStockView;
import br.com.silva.henrique.workerbookings.domain.CompanyWalletRepository;
import br.com.silva.henrique.workerbookings.domain.EventCompanyRepository;
import br.com.silva.henrique.workerbookings.domain.Order;
import br.com.silva.henrique.workerbookings.domain.OrderRepository;
import br.com.silva.henrique.workerbookings.payment.BuyerData;
import br.com.silva.henrique.workerbookings.payment.CheckoutSession;
import br.com.silva.henrique.workerbookings.payment.PaymentGateway;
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
    private final EventCompanyRepository eventCompanyRepository;
    private final CompanyWalletRepository companyWalletRepository;
    private final PaymentGateway paymentGateway;
    private final BigDecimal serviceFeePercentage;

    public BookingConsumer(ObjectMapper objectMapper, OrderRepository orderRepository,
                            BatchStockRepository batchStockRepository, EventCompanyRepository eventCompanyRepository,
                            CompanyWalletRepository companyWalletRepository, PaymentGateway paymentGateway,
                            @Value("${pricing.service-fee-percentage}") BigDecimal serviceFeePercentage) {
        this.objectMapper = objectMapper;
        this.orderRepository = orderRepository;
        this.batchStockRepository = batchStockRepository;
        this.eventCompanyRepository = eventCompanyRepository;
        this.companyWalletRepository = companyWalletRepository;
        this.paymentGateway = paymentGateway;
        this.serviceFeePercentage = serviceFeePercentage;
    }

    @KafkaListener(topics = "tickets-checkout", groupId = "booking-group-1")
    @Transactional
    public void consumeMessage(String jsonMessage) {
        CheckoutMessageDTO message = objectMapper.readValue(jsonMessage, CheckoutMessageDTO.class);
        UUID reservationId = UUID.fromString(message.orderRequestId());

        if (orderRepository.findBySourceReservationId(reservationId).isPresent()) {
            log.info("Pedido para reserva {} já processado — ignorando redelivery do Kafka.", reservationId);
            return;
        }

        UUID eventId = UUID.fromString(message.eventId());
        UUID batchId = UUID.fromString(message.batchId());
        BatchStockView batch = batchStockRepository.findById(batchId).orElseThrow();

        BigDecimal subtotal = batch.getPrice().multiply(BigDecimal.valueOf(message.quantity()));
        BigDecimal serviceFee = subtotal.multiply(serviceFeePercentage)
                .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
        BigDecimal total = subtotal.add(serviceFee);

        String producerWalletId = resolveProducerWalletId(eventId);

        Order newOrder;
        if (producerWalletId == null) {
            log.error("Evento {} sem walletId de pagamento vinculado — pedido da reserva {} não pode ser cobrado.",
                    eventId, reservationId);
            newOrder = new Order(reservationId, eventId, UUID.fromString(message.ticketTypeId()), batchId,
                    UUID.fromString(message.userId()), message.quantity(), batch.getPrice(), subtotal, serviceFee,
                    total, "FAILED", null, null, message.buyerCpfCnpj());
        } else {
            BuyerData buyer = new BuyerData(message.buyerName(), message.buyerEmail(), message.buyerCpfCnpj(),
                    message.buyerPhone(), message.buyerAddress(), message.buyerAddressNumber(),
                    message.buyerPostalCode(), message.buyerProvince());
            CheckoutSession session = paymentGateway.createCheckout(UUID.randomUUID(), total, subtotal, producerWalletId, buyer);
            newOrder = new Order(reservationId, eventId, UUID.fromString(message.ticketTypeId()), batchId,
                    UUID.fromString(message.userId()), message.quantity(), batch.getPrice(), subtotal, serviceFee,
                    total, "PENDING", session.checkoutId(), session.paymentUrl(), message.buyerCpfCnpj());
        }

        orderRepository.save(newOrder);
        log.info("Pedido {} criado com status {} (reserva {}).", newOrder.getId(), newOrder.getStatus(), reservationId);
    }

    private String resolveProducerWalletId(UUID eventId) {
        return eventCompanyRepository.findById(eventId)
                .flatMap(event -> companyWalletRepository.findById(event.getCompanyId()))
                .map(company -> company.getAsaasWalletId())
                .orElse(null);
    }
}
