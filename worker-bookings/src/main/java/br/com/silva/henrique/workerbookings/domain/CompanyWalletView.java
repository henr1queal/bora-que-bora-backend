package br.com.silva.henrique.workerbookings.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.util.UUID;

/**
 * Não-owning — a tabela "companies" pertence ao core-api. Lemos o walletId Asaas vinculado pela
 * produtora e o e-mail de contato (pra avisar a produtora de estornos autoatendidos pelo comprador).
 */
@Entity
@Table(name = "companies")
@Getter
@NoArgsConstructor
public class CompanyWalletView {

    @Id
    private UUID id;

    @Column(name = "asaas_wallet_id")
    private String asaasWalletId;

    private String name;

    @Column(name = "contact_email")
    private String contactEmail;
}
