package br.com.silva.henrique.workerbookings.service;

import br.com.silva.henrique.workerbookings.domain.BatchStockRepository;
import br.com.silva.henrique.workerbookings.domain.BatchStockView;
import br.com.silva.henrique.workerbookings.domain.CompanyWalletRepository;
import br.com.silva.henrique.workerbookings.domain.EventCompanyRepository;
import br.com.silva.henrique.workerbookings.domain.Order;
import br.com.silva.henrique.workerbookings.domain.OrderRepository;
import br.com.silva.henrique.workerbookings.domain.UserRepository;
import br.com.silva.henrique.workerbookings.email.EmailService;
import br.com.silva.henrique.workerbookings.payment.PaymentGateway;
import br.com.silva.henrique.workerbookings.payment.PaymentResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

@Service
public class RefundService {

    private static final Logger log = LoggerFactory.getLogger(RefundService.class);

    private final OrderRepository orderRepository;
    private final PaymentGateway paymentGateway;
    private final UserRepository userRepository;
    private final EmailService emailService;
    private final EventCompanyRepository eventCompanyRepository;
    private final CompanyWalletRepository companyWalletRepository;
    private final BatchStockRepository batchStockRepository;
    private final BatchStockCreditService batchStockCreditService;

    public RefundService(OrderRepository orderRepository, PaymentGateway paymentGateway,
                          UserRepository userRepository, EmailService emailService,
                          EventCompanyRepository eventCompanyRepository, CompanyWalletRepository companyWalletRepository,
                          BatchStockRepository batchStockRepository, BatchStockCreditService batchStockCreditService) {
        this.orderRepository = orderRepository;
        this.paymentGateway = paymentGateway;
        this.userRepository = userRepository;
        this.emailService = emailService;
        this.eventCompanyRepository = eventCompanyRepository;
        this.companyWalletRepository = companyWalletRepository;
        this.batchStockRepository = batchStockRepository;
        this.batchStockCreditService = batchStockCreditService;
    }

    public void refundOne(Order order) {
        boolean refunded = doRefund(order);
        notifyBuyer(order);
        if (refunded) {
            notifyProducer(order);
        }
    }

    /**
     * Usado pelo cancelamento de evento em massa (EventCancellationConsumer) — não notifica por
     * pedido individual. A notificação agregada (1 e-mail por comprador, 1 resumo pra produtora)
     * é feita depois, de uma vez pro evento inteiro, por EventCancellationNotificationService.
     */
    public void refundForEventCancellation(Order order) {
        doRefund(order);
    }

    private boolean doRefund(Order order) {
        try {
            String paymentReference = resolvePaymentReference(order);
            PaymentResult result = paymentGateway.refund(order.getId(), paymentReference, order.getTotalAmount());
            order.setStatus(result.success() ? "REFUNDED" : "REFUND_FAILED");
        } catch (RuntimeException e) {
            log.error("Falha ao estornar pedido {}", order.getId(), e);
            order.setStatus("REFUND_FAILED");
        }
        orderRepository.save(order);
        boolean refunded = "REFUNDED".equals(order.getStatus());
        if (refunded) {
            restockToActiveBatch(order);
        }
        return refunded;
    }

    /**
     * Devolve a unidade pro lote ativo hoje (não o original) — nunca reabre um lote antigo pro
     * comprador ver. O crédito em si (trava a linha, nunca deixa quantityAvailable passar de
     * quantityTotal) mora em BatchStockCreditService — ver o porquê lá.
     */
    private void restockToActiveBatch(Order order) {
        BatchStockView activeBatch = batchStockRepository
                .findFirstByTicketTypeIdAndStatus(order.getTicketTypeId(), "ACTIVE")
                .orElse(null);
        if (activeBatch != null) {
            int novoDisponivel = batchStockCreditService.creditActiveBatch(
                    activeBatch.getId(), order.getQuantity(), order.getId());
            log.info("Pedido {} estornado — {} unidade(s) devolvida(s) ao lote ativo {} (não ao lote original {}) "
                    + "— disponível agora {}/{}.",
                    order.getId(), order.getQuantity(), activeBatch.getId(), order.getBatchId(),
                    novoDisponivel, activeBatch.getQuantityTotal());
            return;
        }

        // Nenhum lote ACTIVE — o tipo de ingresso esgotou por completo (o último lote vendeu tudo e
        // não havia próximo lote SCHEDULED pra assumir). Reabre o lote esgotado de sequência mais
        // alta (o que estava vendendo por último antes de zerar) em vez de simplesmente desistir —
        // é esse lote que teria ficado ACTIVE se o estorno tivesse chegado um instante antes.
        BatchStockView lastSoldOut = batchStockRepository
                .findFirstByTicketTypeIdAndStatusOrderBySequenceDesc(order.getTicketTypeId(), "SOLD_OUT")
                .orElse(null);
        if (lastSoldOut == null) {
            log.info("Pedido {} estornado, mas não há lote ativo nem esgotado pra reabrir no tipo de ingresso {} "
                    + "— estoque não devolvido.", order.getId(), order.getTicketTypeId());
            return;
        }

        BatchStockView reopened = batchStockCreditService.reopenAndCredit(
                lastSoldOut.getId(), order.getQuantity(), order.getId());
        log.info("Pedido {} estornado — nenhum lote ativo pro tipo de ingresso {}; reabriu o lote {} "
                + "(sequência mais alta esgotada) — disponível agora {}/{}.",
                order.getId(), order.getTicketTypeId(), reopened.getId(),
                reopened.getQuantityAvailable(), reopened.getQuantityTotal());
    }

    private void notifyBuyer(Order order) {
        userRepository.findById(order.getBuyerUserId()).ifPresent(buyer -> {
            if ("REFUNDED".equals(order.getStatus())) {
                emailService.sendRefundCompleted(buyer.getEmail(), order.getTotalAmount());
            } else {
                emailService.sendRefundFailed(buyer.getEmail());
            }
        });
    }

    /** Estorno é autoatendido pelo comprador, sem passar pela produtora — ela precisa saber que o valor saiu da conta dela. */
    private void notifyProducer(Order order) {
        eventCompanyRepository.findById(order.getEventId()).ifPresent(event ->
                companyWalletRepository.findById(event.getCompanyId()).ifPresent(company -> {
                    if (company.getContactEmail() != null && !company.getContactEmail().isBlank()) {
                        emailService.sendRefundNotice(company.getContactEmail(), order.getTotalAmount(), event.getName());
                    }
                }));
    }

    /** Pedidos pagos antes desta correção podem não ter o paymentReference resolvido ainda — resolve agora. */
    private String resolvePaymentReference(Order order) {
        if (order.getPaymentReference() != null) {
            return order.getPaymentReference();
        }
        String paymentReference = paymentGateway.resolvePaymentId(order.getAsaasCheckoutId());
        order.setPaymentReference(paymentReference);
        return paymentReference;
    }
}
