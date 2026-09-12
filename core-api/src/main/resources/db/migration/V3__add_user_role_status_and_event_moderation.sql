-- Papel (USER/ROOT) e status (ACTIVE/BANNED) do usuário — habilita a conta ROOT (moderação de
-- eventos, banimento de contas) e o banimento em si.
ALTER TABLE users ADD COLUMN role VARCHAR(20) NOT NULL DEFAULT 'USER';
ALTER TABLE users ADD COLUMN status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE';

-- Motivo de rejeição de um evento enviado pra revisão — nulo enquanto não foi rejeitado (ou depois
-- de reenviado com sucesso). Mostrado pra produtora entender o que corrigir.
ALTER TABLE events ADD COLUMN rejection_reason TEXT;

-- "Publicar" agora passa por revisão do ROOT antes de virar PUBLISHED de verdade.
ALTER TABLE events DROP CONSTRAINT ck_events_status;
ALTER TABLE events ADD CONSTRAINT ck_events_status
    CHECK (status IN ('DRAFT','PENDING_REVIEW','PUBLISHED','CANCELLED'));
