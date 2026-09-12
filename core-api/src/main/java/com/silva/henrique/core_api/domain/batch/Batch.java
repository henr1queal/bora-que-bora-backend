package com.silva.henrique.core_api.domain.batch;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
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
@Table(name = "batches")
@Getter
@Setter
@NoArgsConstructor
public class Batch {

    @Id
    @GeneratedValue
    @UuidGenerator(style = UuidGenerator.Style.VERSION_7)
    private UUID id;

    @Column(nullable = false)
    private UUID ticketTypeId;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false)
    private int sequence;

    @Column(nullable = false)
    private BigDecimal price;

    @Column(nullable = false)
    private int quantityTotal;

    @Column(nullable = false)
    private int quantityAvailable;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private BatchStatus status = BatchStatus.SCHEDULED;

    private Instant startsAt;

    private Instant endsAt;

    private Instant soldOutAt;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @Column(nullable = false)
    private Instant updatedAt;

    public Batch(UUID ticketTypeId, String name, int sequence, BigDecimal price, int quantityTotal,
                 Instant startsAt, Instant endsAt) {
        this.ticketTypeId = ticketTypeId;
        this.name = name;
        this.sequence = sequence;
        this.price = price;
        this.quantityTotal = quantityTotal;
        this.quantityAvailable = quantityTotal;
        this.startsAt = startsAt;
        this.endsAt = endsAt;
    }

    public void activate() {
        this.status = BatchStatus.ACTIVE;
        if (this.startsAt == null) {
            this.startsAt = Instant.now();
        }
    }

    public void close(BatchStatus terminalStatus) {
        this.status = terminalStatus;
        if (terminalStatus == BatchStatus.SOLD_OUT) {
            this.soldOutAt = Instant.now();
        }
    }

    /** Reverte um esgotamento que não se confirmou (reserva que zerou o estoque falhou/expirou). */
    public void reopen() {
        this.status = BatchStatus.ACTIVE;
        this.soldOutAt = null;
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
