package br.com.silva.henrique.workerbookings.service;

import br.com.silva.henrique.workerbookings.domain.BatchStockRepository;
import br.com.silva.henrique.workerbookings.domain.BatchStockView;
import br.com.silva.henrique.workerbookings.domain.CompanyWalletRepository;
import br.com.silva.henrique.workerbookings.domain.CouponRepository;
import br.com.silva.henrique.workerbookings.domain.CouponView;
import br.com.silva.henrique.workerbookings.domain.EventCompanyRepository;
import br.com.silva.henrique.workerbookings.domain.EventCompanyView;
import br.com.silva.henrique.workerbookings.domain.Order;
import br.com.silva.henrique.workerbookings.domain.OrderRepository;
import br.com.silva.henrique.workerbookings.domain.ReferrerRepository;
import br.com.silva.henrique.workerbookings.domain.ReferrerView;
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
    private final CouponRepository couponRepository;
    private final ReferrerRepository referrerRepository;
    private final PaymentGateway paymentGateway;
    private final OrderFailedProducer orderFailedProducer;
    private final BigDecimal serviceFeePercentage;

    public BookingConsumer(ObjectMapper objectMapper, OrderRepository orderRepository,
                            BatchStockRepository batchStockRepository, EventCompanyRepository eventCompanyRepository,
                            CompanyWalletRepository companyWalletRepository, CouponRepository couponRepository,
                            ReferrerRepository referrerRepository, PaymentGateway paymentGateway,
                            OrderFailedProducer orderFailedProducer,
                            @Value("${pricing.service-fee-percentage}") BigDecimal serviceFeePercentage) {
        this.objectMapper = objectMapper;
        this.orderRepository = orderRepository;
        this.batchStockRepository = batchStockRepository;
        this.eventCompanyRepository = eventCompanyRepository;
        this.companyWalletRepository = companyWalletRepository;
        this.couponRepository = couponRepository;
        this.referrerRepository = referrerRepository;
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
        CouponApplication couponApplication = applyCoupon(eventId, message.couponCode(), subtotal, reservationId);
        BigDecimal discountedBase = subtotal.subtract(couponApplication.discountAmount());
        BigDecimal serviceFee = discountedBase.multiply(serviceFeePercentage)
                .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
        BigDecimal total = discountedBase.add(serviceFee);

        EventCompanyView event = eventCompanyRepository.findById(eventId).orElse(null);
        String producerWalletId = resolveProducerWalletId(event);
        String description = message.quantity() + "x ingresso — " + (event != null ? event.getName() : "evento");
        String holderNamesJson = objectMapper.writeValueAsString(message.holderNames());

        Order newOrder;
        if (producerWalletId == null) {
            log.error("Evento {} sem walletId de pagamento vinculado — pedido da reserva {} não pode ser cobrado.",
                    eventId, reservationId);
            newOrder = failedOrder(reservationId, eventId, batchId, message, batch.getPrice(), subtotal, serviceFee,
                    total, holderNamesJson, couponApplication);
        } else {
            BuyerData buyer = new BuyerData(message.buyerName(), message.buyerEmail(), message.buyerCpfCnpj(),
                    message.buyerPhone(), message.buyerAddress(), message.buyerAddressNumber(),
                    message.buyerPostalCode(), message.buyerProvince());
            try {
                // Split pro organizador é sobre a base JÁ descontada — o cupom é criado/controlado
                // pela própria produtora, então é ela quem abre mão da receita do desconto, não a
                // plataforma (cuja margem, a taxa de serviço, já é calculada sobre a base descontada).
                CheckoutSession session = paymentGateway.createCheckout(UUID.randomUUID(), total, discountedBase,
                        producerWalletId, buyer, description);
                newOrder = new Order(reservationId, eventId, UUID.fromString(message.ticketTypeId()), batchId,
                        UUID.fromString(message.userId()), message.quantity(), batch.getPrice(), subtotal, serviceFee,
                        total, "PENDING", session.checkoutId(), session.paymentUrl(), message.buyerCpfCnpj(),
                        holderNamesJson, couponApplication.appliedCode(), couponApplication.discountAmount());
            } catch (RuntimeException ex) {
                log.error("Falha ao criar checkout na Asaas para a reserva {} (evento {}, lote {}, quantidade {}): {}",
                        reservationId, eventId, batchId, message.quantity(), ex.getMessage(), ex);
                newOrder = failedOrder(reservationId, eventId, batchId, message, batch.getPrice(), subtotal, serviceFee,
                        total, holderNamesJson, couponApplication);
            }
        }

        newOrder.setReferrerId(resolveReferrerId(eventId, message.referrerCode()));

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
                               String holderNamesJson, CouponApplication couponApplication) {
        return new Order(reservationId, eventId, UUID.fromString(message.ticketTypeId()), batchId,
                UUID.fromString(message.userId()), message.quantity(), unitPrice, subtotal, serviceFee,
                total, "FAILED", null, null, message.buyerCpfCnpj(), holderNamesJson,
                couponApplication.appliedCode(), couponApplication.discountAmount());
    }

    private String resolveProducerWalletId(EventCompanyView event) {
        if (event == null) {
            return null;
        }
        return companyWalletRepository.findById(event.getCompanyId())
                .map(company -> company.getAsaasWalletId())
                .orElse(null);
    }

    /**
     * Cupom inválido/inativo/sem usos disponíveis nunca derruba o checkout — só segue sem desconto
     * (o preview no frontend já validou antes, isso aqui é só a fonte da verdade no momento real da
     * compra; uma corrida rara entre o preview e o processamento assíncrono não deveria travar a venda).
     */
    private CouponApplication applyCoupon(UUID eventId, String couponCode, BigDecimal subtotal, UUID reservationId) {
        if (couponCode == null || couponCode.isBlank()) {
            return new CouponApplication(null, BigDecimal.ZERO);
        }
        CouponView coupon = couponRepository.findByEventIdAndCodeIgnoreCaseAndActiveTrue(eventId, couponCode).orElse(null);
        if (coupon == null) {
            log.warn("Cupom {} inválido/inativo para o evento {} (reserva {}) — checkout segue sem desconto.",
                    couponCode, eventId, reservationId);
            return new CouponApplication(null, BigDecimal.ZERO);
        }
        if (couponRepository.incrementUsesIfAvailable(coupon.getId()) == 0) {
            log.warn("Cupom {} sem usos disponíveis no momento da reserva {} — checkout segue sem desconto.",
                    couponCode, reservationId);
            return new CouponApplication(null, BigDecimal.ZERO);
        }
        BigDecimal discount = "PERCENTAGE".equals(coupon.getDiscountType())
                ? subtotal.multiply(coupon.getDiscountValue()).divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP)
                : coupon.getDiscountValue();
        return new CouponApplication(coupon.getCode(), discount.min(subtotal));
    }

    private record CouponApplication(String appliedCode, BigDecimal discountAmount) {
    }

    /**
     * Sem repasse automático (ainda não existe walletId de divulgador) — só atribuição pra
     * relatório de comissão. Código inválido/inativo simplesmente não atribui nada, sem bloquear a compra.
     */
    private UUID resolveReferrerId(UUID eventId, String referrerCode) {
        if (referrerCode == null || referrerCode.isBlank()) {
            return null;
        }
        return referrerRepository.findByEventIdAndCodeIgnoreCaseAndActiveTrue(eventId, referrerCode)
                .map(ReferrerView::getId)
                .orElse(null);
    }
}
