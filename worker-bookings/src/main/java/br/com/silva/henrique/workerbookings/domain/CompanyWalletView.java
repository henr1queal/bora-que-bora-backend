package br.com.silva.henrique.workerbookings.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.util.UUID;

/** Não-owning — a tabela "companies" pertence ao core-api. Só lemos o walletId Asaas vinculado pela produtora. */
@Entity
@Table(name = "companies")
@Getter
@NoArgsConstructor
public class CompanyWalletView {

    @Id
    private UUID id;

    @Column(name = "asaas_wallet_id")
    private String asaasWalletId;
}
