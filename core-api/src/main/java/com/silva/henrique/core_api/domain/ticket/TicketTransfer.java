package com.silva.henrique.core_api.domain.ticket;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.UuidGenerator;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

/**
 * Convite de transferência de titularidade — quem inicia é o titular atual (holderUserId do
 * ticket, ou o comprador se ainda não houve transferência nenhuma). Só vira efetiva (ticket
 * clonado, original marcado TRANSFERRED) quando o destinatário aceita logado com o mesmo e-mail
 * convidado — ver TicketTransferService.
 */
@Entity
@Table(name = "ticket_transfers")
@Getter
@Setter
@NoArgsConstructor
public class TicketTransfer {

    /** Prazo generoso e fixo — independente da política de troca de titular do evento (ver Ticket). */
    private static final long EXPIRATION_DAYS = 7;

    @Id
    @GeneratedValue
    @UuidGenerator(style = UuidGenerator.Style.VERSION_7)
    private UUID id;

    @Column(nullable = false)
    private UUID originalTicketId;

    @Column(nullable = false)
    private UUID initiatedByUserId;

    @Column(nullable = false)
    private String recipientEmail;

    @Column(nullable = false)
    private UUID token;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private TicketTransferStatus status = TicketTransferStatus.PENDING;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @Column(nullable = false)
    private Instant expiresAt;

    private Instant acceptedAt;

    public TicketTransfer(UUID originalTicketId, UUID initiatedByUserId, String recipientEmail) {
        this.originalTicketId = originalTicketId;
        this.initiatedByUserId = initiatedByUserId;
        this.recipientEmail = recipientEmail;
        this.token = UUID.randomUUID();
    }

    public boolean isExpired() {
        return Instant.now().isAfter(expiresAt);
    }

    public void accept() {
        this.status = TicketTransferStatus.ACCEPTED;
        this.acceptedAt = Instant.now();
    }

    public void cancel() {
        this.status = TicketTransferStatus.CANCELLED;
    }

    @PrePersist
    void onCreate() {
        createdAt = Instant.now();
        expiresAt = createdAt.plus(EXPIRATION_DAYS, ChronoUnit.DAYS);
    }
}
