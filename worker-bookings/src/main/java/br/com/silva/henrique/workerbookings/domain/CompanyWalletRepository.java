package br.com.silva.henrique.workerbookings.domain;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.UUID;

public interface CompanyWalletRepository extends JpaRepository<CompanyWalletView, UUID> {

    /**
     * Só marca verificado se o walletId atual da empresa ainda for o mesmo usado no teste — se a
     * produtora trocou o walletId enquanto o pagamento de teste estava pendente, não faz sentido
     * marcar o walletId NOVO (não testado) como verificado.
     */
    @Modifying
    @Query(value = "update companies set wallet_verified_at = now() where id = :companyId and asaas_wallet_id = :walletId",
            nativeQuery = true)
    int markWalletVerifiedIfWalletMatches(@Param("companyId") UUID companyId, @Param("walletId") String walletId);
}
