package br.com.silva.henrique.workerbookings.domain;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface BatchStockRepository extends JpaRepository<BatchStockView, UUID> {

    @Modifying
    @Query("update BatchStockView b set b.quantityAvailable = b.quantityAvailable - :quantity where b.id = :id")
    void decrementAvailable(@Param("id") UUID id, @Param("quantity") int quantity);

    Optional<BatchStockView> findFirstByTicketTypeIdAndStatus(UUID ticketTypeId, String status);

    /** O lote esgotado de sequência mais alta é o que estava vendendo por último antes de zerar — é
     * ele que reabre quando um estorno chega e não há nenhum lote ACTIVE pra creditar. */
    Optional<BatchStockView> findFirstByTicketTypeIdAndStatusOrderBySequenceDesc(UUID ticketTypeId, String status);

    /**
     * Trava a linha pra crédito de estorno (incrementAvailable/reopenAndIncrementAvailable de antes
     * viraram isso + mutação em Java + save()) — precisa ler quantityTotal pra nunca deixar
     * quantityAvailable passar do total, então não dá mais pra fazer num único UPDATE cego.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select b from BatchStockView b where b.id = :id")
    Optional<BatchStockView> findByIdForUpdate(@Param("id") UUID id);
}
