CREATE TABLE referrers (
    id UUID PRIMARY KEY,
    event_id UUID NOT NULL REFERENCES events(id),
    name VARCHAR(150) NOT NULL,
    email VARCHAR(255) NOT NULL,
    commission_percentage NUMERIC(5,2) NOT NULL,
    code VARCHAR(20) NOT NULL,
    active BOOLEAN NOT NULL DEFAULT true,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE UNIQUE INDEX ux_referrers_event_id_code ON referrers(event_id, upper(code));
CREATE INDEX ix_referrers_event_id ON referrers(event_id);
