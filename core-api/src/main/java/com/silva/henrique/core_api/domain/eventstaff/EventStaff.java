package com.silva.henrique.core_api.domain.eventstaff;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.UuidGenerator;

import java.time.Instant;
import java.util.UUID;

/** Autoriza um CompanyMember específico a validar ingresso de um evento específico. */
@Entity
@Table(name = "event_staff")
@Getter
@NoArgsConstructor
public class EventStaff {

    @Id
    @GeneratedValue
    @UuidGenerator(style = UuidGenerator.Style.VERSION_7)
    private UUID id;

    @Column(nullable = false)
    private UUID eventId;

    @Column(nullable = false)
    private UUID companyMemberId;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    public EventStaff(UUID eventId, UUID companyMemberId) {
        this.eventId = eventId;
        this.companyMemberId = companyMemberId;
    }

    @PrePersist
    void onCreate() {
        createdAt = Instant.now();
    }
}
