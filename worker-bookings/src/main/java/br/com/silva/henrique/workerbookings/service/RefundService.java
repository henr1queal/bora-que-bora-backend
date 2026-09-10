package br.com.silva.henrique.workerbookings.service;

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

    public RefundService(OrderRepository orderRepository, PaymentGateway paymentGateway,
                          UserRepository userRepository, EmailService emailService) {
        this.orderRepository = orderRepository;
        this.paymentGateway = paymentGateway;
        this.userRepository = userRepository;
        this.emailService = emailService;
    }

    public void refundOne(Order order) {
        try {
            String paymentReference = resolvePaymentReference(order);
            PaymentResult result = paymentGateway.refund(order.getId(), paymentReference, order.getTotalAmount());
            order.setStatus(result.success() ? "REFUNDED" : "REFUND_FAILED");
        } catch (RuntimeException e) {
            log.error("Falha ao estornar pedido {}", order.getId(), e);
            order.setStatus("REFUND_FAILED");
        }
        orderRepository.save(order);
        notifyBuyer(order);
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
