package br.com.silva.henrique.workerbookings.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Immutable;

import java.util.UUID;

/**
 * Não-owning e só leitura — a tabela "referrers" pertence ao core-api (CRUD pela produtora). Aqui
 * só resolvemos o código do link de divulgação pro id, na hora do checkout — sem repasse
 * automático, então não precisa escrever nada nesta tabela (diferente de "coupons").
 */
@Entity
@Table(name = "referrers")
@Immutable
@Getter
@NoArgsConstructor
public class ReferrerView {

    @Id
    private UUID id;

    @Column(name = "event_id")
    private UUID eventId;

    private String code;

    private boolean active;
}
