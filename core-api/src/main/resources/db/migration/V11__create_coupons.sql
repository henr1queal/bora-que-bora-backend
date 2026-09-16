CREATE TABLE coupons (
    id UUID PRIMARY KEY,
    event_id UUID NOT NULL REFERENCES events(id),
    code VARCHAR(40) NOT NULL,
    discount_type VARCHAR(20) NOT NULL,
    discount_value NUMERIC(10,2) NOT NULL,
    max_uses INT,
    uses_count INT NOT NULL DEFAULT 0,
    active BOOLEAN NOT NULL DEFAULT true,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE UNIQUE INDEX ux_coupons_event_id_code ON coupons(event_id, upper(code));
