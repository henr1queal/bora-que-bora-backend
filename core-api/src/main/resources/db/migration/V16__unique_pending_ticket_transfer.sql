-- Garante no banco (não só via check-then-act em Java) que um mesmo ingresso nunca tenha mais de
-- um convite de transferência PENDING ao mesmo tempo — fecha a corrida de duplo clique/duplo Enter
-- que gerava convites (e e-mails) duplicados.
CREATE UNIQUE INDEX ux_ticket_transfers_original_ticket_pending
    ON ticket_transfers(original_ticket_id)
    WHERE status = 'PENDING';
