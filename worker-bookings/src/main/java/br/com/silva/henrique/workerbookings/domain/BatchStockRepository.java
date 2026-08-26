package br.com.silva.henrique.workerbookings.domain;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.UUID;

public interface BatchStockRepository extends JpaRepository<BatchStockView, UUID> {

    @Modifying
    @Query("update BatchStockView b set b.quantityAvailable = b.quantityAvailable - :quantity where b.id = :id")
    void decrementAvailable(@Param("id") UUID id, @Param("quantity") int quantity);
}
