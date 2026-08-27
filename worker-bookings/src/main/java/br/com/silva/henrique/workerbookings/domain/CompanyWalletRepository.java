package br.com.silva.henrique.workerbookings.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface CompanyWalletRepository extends JpaRepository<CompanyWalletView, UUID> {
}
