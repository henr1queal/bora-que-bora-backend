package com.silva.henrique.core_api.domain.referrer;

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

/**
 * Divulgador de um evento — a produtora cadastra nome/e-mail/percentual de comissão, o sistema
 * gera um código curto pro link de divulgação (?ref=código). Sem repasse automático (sem walletId
 * ainda) — worker-bookings só grava o referrerId no pedido pra este relatório poder somar depois.
 */
@Entity
@Table(name = "referrers")
@Getter
@Setter
@NoArgsConstructor
public class Referrer {

    @Id
    @GeneratedValue
    @UuidGenerator(style = UuidGenerator.Style.VERSION_7)
    private UUID id;

    @Column(nullable = false)
    private UUID eventId;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false)
    private String email;

    @Column(nullable = false)
    private BigDecimal commissionPercentage;

    @Column(nullable = false)
    private String code;

    @Column(nullable = false)
    private boolean active = true;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @Column(nullable = false)
    private Instant updatedAt;

    public Referrer(UUID eventId, String name, String email, BigDecimal commissionPercentage) {
        this.eventId = eventId;
        this.name = name;
        this.email = email;
        this.commissionPercentage = commissionPercentage;
        this.code = UUID.randomUUID().toString().replace("-", "").substring(0, 8);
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
