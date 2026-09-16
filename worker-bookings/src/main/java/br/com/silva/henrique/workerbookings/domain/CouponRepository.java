package br.com.silva.henrique.workerbookings.domain;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface CouponRepository extends JpaRepository<CouponView, UUID> {

    Optional<CouponView> findByEventIdAndCodeIgnoreCaseAndActiveTrue(UUID eventId, String code);

    /**
     * Incremento atômico condicional — mesmo princípio de TicketRepository.markUsedIfValid: a
     * condição de limite (maxUses) é reavaliada dentro do próprio UPDATE, então concorrência nunca
     * deixa usesCount passar do limite (0 linhas afetadas = alguém consumiu a última vaga primeiro).
     */
    @Modifying
    @Query("update CouponView c set c.usesCount = c.usesCount + 1 " +
            "where c.id = :id and c.active = true and (c.maxUses is null or c.usesCount < c.maxUses)")
    int incrementUsesIfAvailable(@Param("id") UUID id);
}
