package br.com.silva.henrique.workerbookings.domain;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;
import java.util.UUID;

public interface BatchStockRepository extends JpaRepository<BatchStockView, UUID> {

    @Modifying
    @Query("update BatchStockView b set b.quantityAvailable = b.quantityAvailable - :quantity where b.id = :id")
    void decrementAvailable(@Param("id") UUID id, @Param("quantity") int quantity);

    /** Estorno credita o lote ativo AGORA, não o original — nunca reabre estoque num lote antigo. */
    @Transactional
    @Modifying
    @Query("update BatchStockView b set b.quantityAvailable = b.quantityAvailable + :quantity where b.id = :id")
    void incrementAvailable(@Param("id") UUID id, @Param("quantity") int quantity);

    Optional<BatchStockView> findFirstByTicketTypeIdAndStatus(UUID ticketTypeId, String status);
}
