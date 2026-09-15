-- Índice parcial: só indexa linhas PAID, que é o único filtro usado pela agregação de
-- faturamento da plataforma (GET /admin/platform-stats no core-api). Menor que indexar a coluna
-- status inteira e mais rápido pro caso de uso real.
CREATE INDEX ix_orders_status_paid ON orders (status) WHERE status = 'PAID';
