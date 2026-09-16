package com.silva.henrique.core_api.domain.ticket;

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

/** Um registro por unidade comprada — o "code" é o que vai codificado no QR do ingresso. */
@Entity
@Table(name = "tickets")
@Getter
@Setter
@NoArgsConstructor
public class Ticket {

    @Id
    @GeneratedValue
    @UuidGenerator(style = UuidGenerator.Style.VERSION_7)
    private UUID id;

    @Column(nullable = false)
    private UUID orderId;

    @Column(nullable = false)
    private UUID eventId;

    @Column(nullable = false)
    private UUID ticketTypeId;

    @Column(nullable = false)
    private UUID batchId;

    @Column(nullable = false)
    private UUID buyerUserId;

    @Column(nullable = false)
    private int sequenceInOrder;

    @Column(nullable = false)
    private String code;

    private String buyerCpfCnpj;

    /** Quem vai entrar com este ingresso — diferente do comprador (buyerUserId/buyerCpfCnpj). */
    private String holderName;

    /**
     * Nulo enquanto o titular "é" o comprador (comportamento original). Preenchido quando uma
     * transferência de titularidade entre contas é aceita — só então o titular vira uma conta de
     * verdade, não só um texto livre. Ver TicketTransferService.
     */
    private UUID holderUserId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private TicketStatus status = TicketStatus.VALID;

    private Instant usedAt;

    private UUID usedByUserId;

    private Instant transferredAt;

    /** Aponta pro ticket clonado que assume a validade depois de uma transferência aceita. */
    private UUID supersededByTicketId;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @Column(nullable = false)
    private Instant updatedAt;

    public Ticket(UUID orderId, UUID eventId, UUID ticketTypeId, UUID batchId, UUID buyerUserId,
                  int sequenceInOrder, String code, String buyerCpfCnpj) {
        this(orderId, eventId, ticketTypeId, batchId, buyerUserId, sequenceInOrder, code, buyerCpfCnpj, null);
    }

    public Ticket(UUID orderId, UUID eventId, UUID ticketTypeId, UUID batchId, UUID buyerUserId,
                  int sequenceInOrder, String code, String buyerCpfCnpj, String holderName) {
        this.orderId = orderId;
        this.eventId = eventId;
        this.ticketTypeId = ticketTypeId;
        this.batchId = batchId;
        this.buyerUserId = buyerUserId;
        this.sequenceInOrder = sequenceInOrder;
        this.code = code;
        this.buyerCpfCnpj = buyerCpfCnpj;
        this.holderName = holderName;
    }

    public void cancel() {
        if (this.status == TicketStatus.VALID) {
            this.status = TicketStatus.CANCELLED;
        }
    }

    /**
     * Clone com novo código (novo QR) — o titular novo é dono de conta de verdade a partir daqui,
     * diferente do holderName textual original. Mesmo pedido/evento/tipo/lote/comprador do original
     * (histórico financeiro não muda, só quem controla o ingresso).
     */
    public static Ticket cloneForTransfer(Ticket original, String newCode, UUID newHolderUserId, String newHolderName) {
        Ticket clone = new Ticket(original.orderId, original.eventId, original.ticketTypeId, original.batchId,
                original.buyerUserId, original.sequenceInOrder, newCode, original.buyerCpfCnpj, newHolderName);
        clone.holderUserId = newHolderUserId;
        return clone;
    }

    /** Marca este ticket como superado por uma transferência aceita — nunca mais valida na portaria. */
    public void transferTo(UUID newTicketId) {
        this.status = TicketStatus.TRANSFERRED;
        this.transferredAt = Instant.now();
        this.supersededByTicketId = newTicketId;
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
