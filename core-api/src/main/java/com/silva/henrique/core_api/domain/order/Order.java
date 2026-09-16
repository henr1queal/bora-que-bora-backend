package com.silva.henrique.core_api.domain.order;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Immutable;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Somente leitura — a tabela "orders" pertence ao worker-bookings (é ele quem migra e escreve nela,
 * ao consumir o checkout do Kafka). Aqui só serve para o core-api expor "meus pedidos" ao usuário logado.
 */
@Entity
@Table(name = "orders")
@Immutable
@Getter
@NoArgsConstructor
public class Order {

    @Id
    private UUID id;

    @Column(name = "source_reservation_id")
    private UUID sourceReservationId;

    @Column(name = "event_id")
    private UUID eventId;

    @Column(name = "ticket_type_id")
    private UUID ticketTypeId;

    @Column(name = "batch_id")
    private UUID batchId;

    @Column(name = "buyer_user_id")
    private UUID buyerUserId;

    private int quantity;

    @Column(name = "unit_price")
    private BigDecimal unitPrice;

    @Column(name = "subtotal_amount")
    private BigDecimal subtotalAmount;

    @Column(name = "service_fee_amount")
    private BigDecimal serviceFeeAmount;

    @Column(name = "total_amount")
    private BigDecimal totalAmount;

    private String status;

    @Column(name = "payment_reference")
    private String paymentReference;

    @Column(name = "payment_url")
    private String paymentUrl;

    @Column(name = "buyer_cpf_cnpj")
    private String buyerCpfCnpj;

    /** JSON de List<String>, um nome por unidade (mesma ordem do sequenceInOrder dos tickets gerados). */
    @Column(name = "holder_names")
    private String holderNamesJson;

    @Column(name = "coupon_code")
    private String couponCode;

    @Column(name = "discount_amount")
    private BigDecimal discountAmount;

    @Column(name = "referrer_id")
    private UUID referrerId;

    @Column(name = "created_at")
    private Instant createdAt;
}
