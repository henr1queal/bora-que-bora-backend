package br.com.silva.henrique.workerbookings.service;

import br.com.silva.henrique.workerbookings.domain.BatchStockRepository;
import br.com.silva.henrique.workerbookings.domain.CompanyWalletRepository;
import br.com.silva.henrique.workerbookings.domain.Order;
import br.com.silva.henrique.workerbookings.domain.OrderRepository;
import br.com.silva.henrique.workerbookings.domain.UserRepository;
import br.com.silva.henrique.workerbookings.domain.WalletVerificationRepository;
import br.com.silva.henrique.workerbookings.domain.WalletVerificationView;
import br.com.silva.henrique.workerbookings.email.EmailService;
import br.com.silva.henrique.workerbookings.payment.PaymentGateway;
import br.com.silva.henrique.workerbookings.records.AsaasWebhookEventDTO;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AsaasWebhookService {

    private static final Logger log = LoggerFactory.getLogger(AsaasWebhookService.class);

    private final OrderRepository orderRepository;
    private final BatchStockRepository batchStockRepository;
    private final PaymentGateway paymentGateway;
    private final UserRepository userRepository;
    private final EmailService emailService;
    private final OrderPaidProducer orderPaidProducer;
    private final OrderFailedProducer orderFailedProducer;
    private final WalletVerificationRepository walletVerificationRepository;
    private final CompanyWalletRepository companyWalletRepository;

    public AsaasWebhookService(OrderRepository orderRepository, BatchStockRepository batchStockRepository,
                                PaymentGateway paymentGateway, UserRepository userRepository,
                                EmailService emailService, OrderPaidProducer orderPaidProducer,
                                OrderFailedProducer orderFailedProducer,
                                WalletVerificationRepository walletVerificationRepository,
                                CompanyWalletRepository companyWalletRepository) {
        this.orderRepository = orderRepository;
        this.batchStockRepository = batchStockRepository;
        this.paymentGateway = paymentGateway;
        this.userRepository = userRepository;
        this.emailService = emailService;
        this.orderPaidProducer = orderPaidProducer;
        this.orderFailedProducer = orderFailedProducer;
        this.walletVerificationRepository = walletVerificationRepository;
        this.companyWalletRepository = companyWalletRepository;
    }

    @Transactional
    public void process(AsaasWebhookEventDTO webhookEvent) {
        String checkoutId = webhookEvent.checkout().id();

        switch (webhookEvent.event()) {
            case "CHECKOUT_PAID" -> handlePaid(checkoutId, webhookEvent.id());
            case "CHECKOUT_CANCELED", "CHECKOUT_EXPIRED" -> handleFailed(checkoutId, webhookEvent.id());
            default -> log.info("Evento {} ({}) ignorado — não afeta o pedido.", webhookEvent.event(), checkoutId);
        }
    }

    private void handlePaid(String checkoutId, String eventId) {
        // update condicional: só decrementa estoque no caminho que realmente transicionou PENDING -> PAID,
        // isso já cobre reentrega de webhook (at-least-once) sem precisar guardar o id do evento à parte
        if (orderRepository.markPaidIfPending(checkoutId) == 0) {
            if (walletVerificationRepository.markPaidIfAwaiting(checkoutId) > 0) {
                handleWalletVerificationPaid(checkoutId, eventId);
            } else {
                log.info("Evento {} — checkout {} já processado ou pedido inexistente, ignorando.", eventId, checkoutId);
            }
            return;
        }
        Order order = orderRepository.findByAsaasCheckoutId(checkoutId).orElseThrow();
        batchStockRepository.decrementAvailable(order.getBatchId(), order.getQuantity());

        // melhor-esforço: se falhar, o pedido já está PAID e o estoque já baixou (o que importa) —
        // RefundService resolve isso sob demanda depois, na hora de um estorno.
        try {
            order.setPaymentReference(paymentGateway.resolvePaymentId(checkoutId));
            orderRepository.save(order);
        } catch (RuntimeException e) {
            log.warn("Não foi possível resolver o payment id da Asaas pro checkout {} agora — vai ser " +
                    "resolvido na hora do estorno, se precisar.", checkoutId, e);
        }

        userRepository.findById(order.getBuyerUserId())
                .ifPresent(buyer -> emailService.sendPurchaseConfirmed(buyer.getEmail(), order.getQuantity(), order.getTotalAmount()));

        orderPaidProducer.publish(order.getId());

        log.info("Pedido {} confirmado como PAID (checkout {}, evento {}).", order.getId(), checkoutId, eventId);
    }

    private void handleWalletVerificationPaid(String checkoutId, String eventId) {
        WalletVerificationView verification = walletVerificationRepository.findByAsaasCheckoutId(checkoutId).orElseThrow();

        // melhor-esforço, mesmo padrão do pedido normal — se falhar, WalletVerificationRefundJob resolve na hora do estorno.
        try {
            walletVerificationRepository.setPaymentReference(verification.getId(),
                    paymentGateway.resolvePaymentId(checkoutId));
        } catch (RuntimeException e) {
            log.warn("Não foi possível resolver o payment id da Asaas pro checkout de teste {} agora — vai ser " +
                    "resolvido na hora do estorno automático.", checkoutId, e);
        }

        int updated = companyWalletRepository.markWalletVerifiedIfWalletMatches(verification.getCompanyId(),
                verification.getWalletIdSnapshot());
        if (updated == 0) {
            log.warn("Empresa {} trocou o walletId enquanto o teste {} estava pendente — walletId {} NÃO foi " +
                    "marcado como verificado.", verification.getCompanyId(), verification.getId(), verification.getWalletIdSnapshot());
        }

        log.info("Teste de recebimento {} confirmado como pago (checkout {}, evento {}) — estorno automático em breve.",
                verification.getId(), checkoutId, eventId);
    }

    private void handleFailed(String checkoutId, String eventId) {
        if (orderRepository.markFailedIfPending(checkoutId) == 0) {
            if (walletVerificationRepository.markFailedIfAwaiting(checkoutId) > 0) {
                log.info("Teste de recebimento marcado como FAILED (checkout {}, evento {}).", checkoutId, eventId);
            } else {
                log.info("Evento {} — checkout {} já processado ou pedido inexistente, ignorando.", eventId, checkoutId);
            }
            return;
        }
        log.info("Pedido marcado como FAILED (checkout {}, evento {}).", checkoutId, eventId);

        Order order = orderRepository.findByAsaasCheckoutId(checkoutId).orElseThrow();
        orderFailedProducer.publish(order.getId(), order.getBatchId(), order.getQuantity());
    }
}
