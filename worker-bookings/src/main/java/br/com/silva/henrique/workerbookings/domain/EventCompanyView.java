package br.com.silva.henrique.workerbookings.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.util.UUID;

/** Não-owning — a tabela "events" pertence ao core-api. Só lemos o company_id pra resolver o walletId da produtora. */
@Entity
@Table(name = "events")
@Getter
@NoArgsConstructor
public class EventCompanyView {

    @Id
    private UUID id;

    @Column(name = "company_id")
    private UUID companyId;
}
