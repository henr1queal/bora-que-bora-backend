package br.com.silva.henrique.workerbookings.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.UuidGenerator;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "orders")
@Getter
@Setter
@NoArgsConstructor
public class Order {

    @Id
    @GeneratedValue
    @UuidGenerator(style = UuidGenerator.Style.VERSION_7)
    private UUID id;

    @Column(nullable = false)
    private UUID sourceReservationId;

    @Column(nullable = false)
    private UUID eventId;

    @Column(nullable = false)
    private UUID ticketTypeId;

    @Column(nullable = false)
    private UUID batchId;

    @Column(nullable = false)
    private UUID buyerUserId;

    @Column(nullable = false)
    private int quantity;

    @Column(nullable = false)
    private BigDecimal unitPrice;

    @Column(nullable = false)
    private BigDecimal subtotalAmount;

    @Column(nullable = false)
    private BigDecimal serviceFeeAmount;

    @Column(nullable = false)
    private BigDecimal totalAmount;

    @Column(nullable = false)
    private String status;

    private String paymentReference;

    @Column(name = "asaas_checkout_id")
    private String asaasCheckoutId;

    @Column(name = "payment_url")
    private String paymentUrl;

    @Column(name = "buyer_cpf_cnpj")
    private String buyerCpfCnpj;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @Column(nullable = false)
    private Instant updatedAt;

    public Order(UUID sourceReservationId, UUID eventId, UUID ticketTypeId, UUID batchId, UUID buyerUserId,
                 int quantity, BigDecimal unitPrice, BigDecimal subtotalAmount, BigDecimal serviceFeeAmount,
                 BigDecimal totalAmount, String status, String asaasCheckoutId, String paymentUrl,
                 String buyerCpfCnpj) {
        this.sourceReservationId = sourceReservationId;
        this.eventId = eventId;
        this.ticketTypeId = ticketTypeId;
        this.batchId = batchId;
        this.buyerUserId = buyerUserId;
        this.quantity = quantity;
        this.unitPrice = unitPrice;
        this.subtotalAmount = subtotalAmount;
        this.serviceFeeAmount = serviceFeeAmount;
        this.totalAmount = totalAmount;
        this.status = status;
        this.asaasCheckoutId = asaasCheckoutId;
        this.paymentUrl = paymentUrl;
        this.buyerCpfCnpj = buyerCpfCnpj;
    }

    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        createdAt = now;
        updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = Instant.now();
    }
}
