package br.com.silva.henrique.workerbookings.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.util.UUID;

/**
 * Não-owning — a tabela "ticket_types" pertence ao core-api. Só o nome, usado em texto de e-mail
 * (resumo de cancelamento/estorno), nunca em decisão de negócio.
 */
@Entity
@Table(name = "ticket_types")
@Getter
@NoArgsConstructor
public class TicketTypeView {

    @Id
    private UUID id;

    private String name;
}
