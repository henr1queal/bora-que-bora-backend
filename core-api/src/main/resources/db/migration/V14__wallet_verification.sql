ALTER TABLE companies ADD COLUMN wallet_verified_at TIMESTAMPTZ;

CREATE TABLE wallet_verifications (
    id UUID PRIMARY KEY,
    company_id UUID NOT NULL REFERENCES companies(id),
    wallet_id_snapshot VARCHAR(64) NOT NULL,
    amount NUMERIC(10,2) NOT NULL,
    status VARCHAR(20) NOT NULL,
    asaas_checkout_id VARCHAR(64),
    asaas_payment_id VARCHAR(64),
    checkout_url TEXT,
    failure_reason VARCHAR(255),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    paid_at TIMESTAMPTZ,
    refunded_at TIMESTAMPTZ,
    CONSTRAINT ck_wallet_verifications_status
        CHECK (status IN ('PENDING_CHECKOUT', 'AWAITING_PAYMENT', 'PAID', 'REFUNDED', 'FAILED'))
);
CREATE INDEX ix_wallet_verifications_company_id ON wallet_verifications(company_id);
