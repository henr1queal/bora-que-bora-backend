CREATE TABLE orders (
    id UUID PRIMARY KEY,
    source_reservation_id UUID NOT NULL,
    event_id UUID NOT NULL,
    ticket_type_id UUID NOT NULL,
    batch_id UUID NOT NULL,
    buyer_user_id UUID NOT NULL,
    quantity INT NOT NULL,
    unit_price NUMERIC(12,2) NOT NULL,
    subtotal_amount NUMERIC(12,2) NOT NULL,
    service_fee_amount NUMERIC(12,2) NOT NULL,
    total_amount NUMERIC(12,2) NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    payment_reference VARCHAR(255),
    asaas_checkout_id VARCHAR(64),
    payment_url TEXT,
    buyer_cpf_cnpj VARCHAR(20),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT ck_orders_status CHECK (status IN ('PENDING','PAID','REFUNDED','FAILED','CANCELLED','REFUND_FAILED')),
    CONSTRAINT ux_orders_source_reservation_id UNIQUE (source_reservation_id),
    CONSTRAINT ux_orders_asaas_checkout_id UNIQUE (asaas_checkout_id)
);
CREATE INDEX ix_orders_buyer_user_id ON orders(buyer_user_id);
CREATE INDEX ix_orders_event_id ON orders(event_id);
CREATE INDEX ix_orders_batch_id ON orders(batch_id);
