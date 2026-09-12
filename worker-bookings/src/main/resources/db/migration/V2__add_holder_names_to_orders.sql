-- Nome de quem vai usar cada ingresso (não confundir com o comprador) — um JSON de lista de strings,
-- na mesma ordem em que os tickets são gerados (sequence_in_order). Nullable: pedidos criados antes
-- desta coluna existir ficam sem essa informação, sem quebrar nada.
ALTER TABLE orders ADD COLUMN holder_names TEXT;
