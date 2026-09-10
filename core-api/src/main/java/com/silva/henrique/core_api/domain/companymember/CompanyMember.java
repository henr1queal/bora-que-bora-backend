package com.silva.henrique.core_api.domain.companymember;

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

import java.time.Instant;
import java.util.UUID;

/** Equipe da produtora autorizada a validar ingresso na portaria (além do dono, que já tem acesso). */
@Entity
@Table(name = "company_members")
@Getter
@Setter
@NoArgsConstructor
public class CompanyMember {

    @Id
    @GeneratedValue
    @UuidGenerator(style = UuidGenerator.Style.VERSION_7)
    private UUID id;

    @Column(nullable = false)
    private UUID companyId;

    @Column(nullable = false)
    private String email;

    private UUID userId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private CompanyMemberRole role = CompanyMemberRole.STAFF;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private CompanyMemberStatus status = CompanyMemberStatus.PENDING;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @Column(nullable = false)
    private Instant updatedAt;

    public CompanyMember(UUID companyId, String email) {
        this.companyId = companyId;
        this.email = email;
    }

    /** Chamado quando um usuário com o e-mail convidado termina de se cadastrar. */
    public void activate(UUID userId) {
        this.userId = userId;
        this.status = CompanyMemberStatus.ACTIVE;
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
