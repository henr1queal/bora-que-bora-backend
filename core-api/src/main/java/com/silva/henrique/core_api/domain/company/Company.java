package com.silva.henrique.core_api.domain.company;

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
import org.hibernate.annotations.SQLRestriction;
import org.hibernate.annotations.UuidGenerator;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "companies")
@SQLRestriction("deleted_at IS NULL")
@Getter
@Setter
@NoArgsConstructor
public class Company {

    @Id
    @GeneratedValue
    @UuidGenerator(style = UuidGenerator.Style.VERSION_7)
    private UUID id;

    @Column(nullable = false)
    private UUID ownerUserId;

    @Column(nullable = false)
    private String name;

    private String document;

    private String contactEmail;

    private String contactPhone;

    @Column(length = 1000)
    private String about;

    private String asaasWalletId;

    /**
     * Nulo até um pagamento de teste confirmar que este walletId de fato recebe (ver
     * WalletVerification/CompanyService.requestWalletVerification) — zerado sempre que o walletId
     * muda, pra nunca ficar "verificado" pra um wallet diferente do atual.
     */
    private Instant walletVerifiedAt;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @Column(nullable = false)
    private Instant updatedAt;

    private Instant deletedAt;

    public Company(UUID ownerUserId, String name, String document, String contactEmail, String contactPhone) {
        this.ownerUserId = ownerUserId;
        this.name = name;
        this.document = document;
        this.contactEmail = contactEmail;
        this.contactPhone = contactPhone;
    }

    public boolean isOwnedBy(UUID userId) {
        return ownerUserId.equals(userId);
    }

    public void linkAsaasWallet(String walletId) {
        this.asaasWalletId = walletId;
        this.walletVerifiedAt = null;
    }

    public void markWalletVerified() {
        this.walletVerifiedAt = Instant.now();
    }

    public void softDelete() {
        this.deletedAt = Instant.now();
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
