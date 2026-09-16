package br.com.silva.henrique.workerbookings.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Não-owning — a tabela "coupons" pertence ao core-api (CRUD/gestão do cupom pela produtora). Aqui
 * só validamos e incrementamos usesCount atomicamente na hora do checkout — mesmo padrão já usado
 * pra "batches" (ver BatchStockView).
 */
@Entity
@Table(name = "coupons")
@Getter
@NoArgsConstructor
public class CouponView {

    @Id
    private UUID id;

    @Column(name = "event_id")
    private UUID eventId;

    private String code;

    @Column(name = "discount_type")
    private String discountType;

    @Column(name = "discount_value")
    private BigDecimal discountValue;

    @Column(name = "max_uses")
    private Integer maxUses;

    @Column(name = "uses_count")
    private int usesCount;

    private boolean active;
}
