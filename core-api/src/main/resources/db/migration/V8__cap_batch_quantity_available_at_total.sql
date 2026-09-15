-- Limpa qualquer linha hoje inconsistente (bug real de produção: crédito de estorno sem teto deixou
-- quantity_available passar de quantity_total) antes de travar a constraint, senão a migration falha.
UPDATE batches SET quantity_available = quantity_total WHERE quantity_available > quantity_total;

ALTER TABLE batches ADD CONSTRAINT chk_batches_quantity_available_le_total
    CHECK (quantity_available <= quantity_total);
