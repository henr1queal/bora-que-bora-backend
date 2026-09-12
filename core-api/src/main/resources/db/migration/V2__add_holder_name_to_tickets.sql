-- Nome de quem vai entrar com este ingresso — diferente do comprador (buyer_user_id/buyer_cpf_cnpj).
-- Nullable: tickets gerados antes desta coluna existir ficam sem essa informação (a UI cai pro nome
-- do comprador nesse caso), sem quebrar nada.
ALTER TABLE tickets ADD COLUMN holder_name VARCHAR(200);
