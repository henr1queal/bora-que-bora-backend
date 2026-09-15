package br.com.silva.henrique.workerbookings.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Não-owning — a tabela "batches" pertence ao core-api (é ele quem migra e escreve o preço/lote ativo).
 * Aqui só lemos o preço autoritativo no checkout (nunca confiar no preço vindo do Kafka) e decrementamos
 * o estoque em Postgres depois de confirmar o pedido (o Redis já é a verdade "quente" durante a janela ACTIVE).
 */
@Entity
@Table(name = "batches")
@Getter
@NoArgsConstructor
public class BatchStockView {

    @Id
    private UUID id;

    @Column(name = "ticket_type_id")
    private UUID ticketTypeId;

    private BigDecimal price;

    @Setter
    @Column(name = "quantity_available")
    private int quantityAvailable;

    @Column(name = "quantity_total")
    private int quantityTotal;

    @Setter
    private String status;

    private int sequence;

    @Setter
    @Column(name = "sold_out_at")
    private Instant soldOutAt;
}
