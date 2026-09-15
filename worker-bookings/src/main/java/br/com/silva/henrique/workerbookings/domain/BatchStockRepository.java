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

    /** O lote esgotado de sequência mais alta é o que estava vendendo por último antes de zerar — é
     * ele que reabre quando um estorno chega e não há nenhum lote ACTIVE pra creditar. */
    Optional<BatchStockView> findFirstByTicketTypeIdAndStatusOrderBySequenceDesc(UUID ticketTypeId, String status);

    /** Reverte um esgotamento — equivalente a Batch.reopen() do core-api, mas aplicado direto pela
     * tabela compartilhada (worker-bookings não tem acesso ao processo do core-api pra chamar o
     * método Java). Soma a quantidade estornada no mesmo UPDATE — não fica zerado sem estoque entre
     * as duas escritas. */
    @Transactional
    @Modifying
    @Query("update BatchStockView b set b.status = 'ACTIVE', b.soldOutAt = null, "
            + "b.quantityAvailable = b.quantityAvailable + :quantity where b.id = :id")
    void reopenAndIncrementAvailable(@Param("id") UUID id, @Param("quantity") int quantity);
}
