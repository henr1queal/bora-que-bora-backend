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
 * Somente leitura — a tabela "users" pertence ao core-api. Aqui só serve pra resolver nome/e-mail
 * do comprador na hora de mandar e-mail transacional (confirmação de compra, estorno).
 */
@Entity
@Table(name = "users")
@Immutable
@Getter
@NoArgsConstructor
public class User {

    @Id
    private UUID id;

    private String name;

    private String email;
}
