package com.silva.henrique.core_api.service;

import com.silva.henrique.core_api.domain.order.OrderRepository;
import com.silva.henrique.core_api.web.dto.OrderOutput;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

import java.util.UUID;

@Service
public class OrderService {

    private final OrderRepository orderRepository;

    public OrderService(OrderRepository orderRepository) {
        this.orderRepository = orderRepository;
    }

    public Page<OrderOutput> listMine(UUID buyerUserId, Pageable pageable) {
        return orderRepository.findByBuyerUserIdOrderByCreatedAtDesc(buyerUserId, pageable)
                .map(order -> new OrderOutput(order.getId(), order.getSourceReservationId(), order.getEventId(),
                        order.getTicketTypeId(), order.getBatchId(), order.getQuantity(), order.getUnitPrice(),
                        order.getSubtotalAmount(), order.getServiceFeeAmount(), order.getTotalAmount(),
                        order.getStatus(), order.getPaymentUrl(), order.getCreatedAt()));
    }
}
