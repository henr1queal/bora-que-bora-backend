package com.silva.henrique.core_api.domain.event;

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
import org.hibernate.annotations.SQLRestriction;
import org.hibernate.annotations.UuidGenerator;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "events")
@SQLRestriction("deleted_at IS NULL")
@Getter
@Setter
@NoArgsConstructor
public class Event {

    @Id
    @GeneratedValue
    @UuidGenerator(style = UuidGenerator.Style.VERSION_7)
    private UUID id;

    @Column(nullable = false)
    private UUID companyId;

    @Column(nullable = false)
    private String name;

    @Column(columnDefinition = "TEXT")
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 2)
    private BrazilianState state;

    @Column(nullable = false)
    private String city;

    private String street;

    private String imageUrl;

    private String imageThumbnailUrl;

    @Column(nullable = false)
    private Instant startsAt;

    /**
     * Nula pra eventos criados antes desta funcionalidade existir (não trava edição do resto do
     * perfil desses eventos — mesmo espírito do CNPJ opcional pra empresa já cadastrada). Obrigatória
     * daqui pra frente via EventInput (@NotNull) tanto em create quanto em update.
     */
    @Enumerated(EnumType.STRING)
    private AgeRating ageRating;

    /**
     * Configurável pela produtora (default 48 — preserva o comportamento hardcoded de antes). O
     * prazo de estorno vira min(compra+7dias, startsAt-refundCutoffHours) em OrderService — o piso
     * legal de 7 dias (CDC, compra fora de estabelecimento físico) nunca é substituído, só o lado
     * "proximidade do evento" é ajustável pela produtora.
     */
    @Column(nullable = false)
    private int refundCutoffHours = 48;

    @Column(nullable = false)
    private boolean holderNameChangeEnabled = true;

    /** Nulo = sem limite extra além da regra já existente (só antes do check-in). */
    private Integer holderNameChangeCutoffHours;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private EventStatus status = EventStatus.DRAFT;

    @Column(columnDefinition = "TEXT")
    private String rejectionReason;

    @Column(nullable = false)
    private boolean gatesOpen = false;

    /** Opcional — só preenchido se a produtora quiser encerramento automático por horário (ver EventScheduler). */
    private Instant endsAt;

    /** Quando o evento de fato encerrou (manual ou automático). Null = ainda não encerrou. */
    private Instant endedAt;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @Column(nullable = false)
    private Instant updatedAt;

    private Instant deletedAt;

    public Event(UUID companyId, String name, String description, BrazilianState state, String city, String street,
                 Instant startsAt) {
        this.companyId = companyId;
        this.name = name;
        this.description = description;
        this.state = state;
        this.city = city;
        this.street = street;
        this.startsAt = startsAt;
    }

    /** Produtora clica em "publicar" — vai pra fila de revisão, não fica público ainda. */
    public void submitForReview() {
        this.status = EventStatus.PENDING_REVIEW;
        this.rejectionReason = null;
    }

    public void approve() {
        this.status = EventStatus.PUBLISHED;
    }

    /** Volta pra rascunho com o motivo, pra produtora corrigir e reenviar. */
    public void reject(String reason) {
        this.status = EventStatus.DRAFT;
        this.rejectionReason = reason;
    }

    public void openGates() {
        this.gatesOpen = true;
    }

    public void closeGates() {
        this.gatesOpen = false;
    }

    /** Encerra o evento — fecha o portão junto (bloqueio automático de novas validações). Idempotente na prática (ver EventService). */
    public void end() {
        this.endedAt = Instant.now();
        this.gatesOpen = false;
    }

    public void cancel() {
        this.status = EventStatus.CANCELLED;
    }

    public void linkImages(String imageUrl, String imageThumbnailUrl) {
        this.imageUrl = imageUrl;
        this.imageThumbnailUrl = imageThumbnailUrl;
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
