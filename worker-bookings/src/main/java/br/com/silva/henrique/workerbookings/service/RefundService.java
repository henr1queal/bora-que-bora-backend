package br.com.silva.henrique.workerbookings.service;

import br.com.silva.henrique.workerbookings.domain.Order;
import br.com.silva.henrique.workerbookings.domain.OrderRepository;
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

    public RefundService(OrderRepository orderRepository, PaymentGateway paymentGateway) {
        this.orderRepository = orderRepository;
        this.paymentGateway = paymentGateway;
    }

    public void refundOne(Order order) {
        try {
            PaymentResult result = paymentGateway.refund(order.getId(), order.getPaymentReference(), order.getTotalAmount());
            order.setStatus(result.success() ? "REFUNDED" : "REFUND_FAILED");
        } catch (RuntimeException e) {
            log.error("Falha ao estornar pedido {}", order.getId(), e);
            order.setStatus("REFUND_FAILED");
        }
        orderRepository.save(order);
    }
}
