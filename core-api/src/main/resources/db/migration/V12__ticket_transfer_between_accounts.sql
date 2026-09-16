ALTER TABLE tickets ADD COLUMN holder_user_id UUID REFERENCES users(id);
ALTER TABLE tickets ADD COLUMN transferred_at TIMESTAMPTZ;
ALTER TABLE tickets ADD COLUMN superseded_by_ticket_id UUID REFERENCES tickets(id);

ALTER TABLE tickets DROP CONSTRAINT ck_tickets_status;
ALTER TABLE tickets ADD CONSTRAINT ck_tickets_status CHECK (status IN ('VALID','USED','CANCELLED','TRANSFERRED'));

-- Uma transferência clona o ticket (novo código/QR) mantendo o mesmo order_id + sequence_in_order
-- do original — o original vira TRANSFERRED, nunca mais é "ativo". A unicidade original bastava
-- porque só existia 1 linha por sequência; agora precisa ignorar as linhas já superadas.
ALTER TABLE tickets DROP CONSTRAINT ux_tickets_order_sequence;
CREATE UNIQUE INDEX ux_tickets_order_sequence_active ON tickets(order_id, sequence_in_order)
    WHERE status <> 'TRANSFERRED';

CREATE TABLE ticket_transfers (
    id UUID PRIMARY KEY,
    original_ticket_id UUID NOT NULL REFERENCES tickets(id),
    initiated_by_user_id UUID NOT NULL REFERENCES users(id),
    recipient_email VARCHAR(255) NOT NULL,
    token UUID NOT NULL,
    status VARCHAR(20) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    expires_at TIMESTAMPTZ NOT NULL,
    accepted_at TIMESTAMPTZ,
    CONSTRAINT ck_ticket_transfers_status CHECK (status IN ('PENDING','ACCEPTED','CANCELLED','EXPIRED'))
);
CREATE UNIQUE INDEX ux_ticket_transfers_token ON ticket_transfers(token);
CREATE INDEX ix_ticket_transfers_original_ticket_id ON ticket_transfers(original_ticket_id);
