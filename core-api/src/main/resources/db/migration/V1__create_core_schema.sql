CREATE TABLE users (
    id UUID PRIMARY KEY,
    name VARCHAR(150) NOT NULL,
    email VARCHAR(255) NOT NULL,
    password_hash VARCHAR(255) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT ux_users_email UNIQUE (email)
);

CREATE TABLE companies (
    id UUID PRIMARY KEY,
    owner_user_id UUID NOT NULL REFERENCES users(id),
    name VARCHAR(200) NOT NULL,
    document VARCHAR(32) UNIQUE,
    contact_email VARCHAR(255),
    contact_phone VARCHAR(32),
    asaas_wallet_id VARCHAR(64),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    deleted_at TIMESTAMPTZ
);
-- um usuário tem no máximo 1 empresa ativa por vez (companies soft-deletadas não contam)
CREATE UNIQUE INDEX ux_companies_owner_user_id ON companies(owner_user_id) WHERE deleted_at IS NULL;

CREATE TABLE events (
    id UUID PRIMARY KEY,
    company_id UUID NOT NULL REFERENCES companies(id),
    name VARCHAR(200) NOT NULL,
    description TEXT,
    state VARCHAR(2) NOT NULL,
    city VARCHAR(150) NOT NULL,
    street VARCHAR(300),
    image_url VARCHAR(500),
    image_thumbnail_url VARCHAR(500),
    starts_at TIMESTAMPTZ NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'DRAFT',
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    deleted_at TIMESTAMPTZ,
    CONSTRAINT ck_events_status CHECK (status IN ('DRAFT','PUBLISHED','CANCELLED'))
);
CREATE INDEX ix_events_company_id ON events(company_id);
CREATE INDEX ix_events_state_city ON events(state, city);
-- filtro mais comum de todos (catálogo público, WHERE status = 'PUBLISHED') + já cobre o ORDER BY do EventRepository.search
CREATE INDEX ix_events_status_created_at ON events(status, created_at DESC);
-- casa exatamente com to_tsvector('portuguese', e.name) @@ websearch_to_tsquery(...) do EventRepository.search
CREATE INDEX ix_events_name_fts ON events USING GIN (to_tsvector('portuguese', name));

CREATE TABLE ticket_types (
    id UUID PRIMARY KEY,
    event_id UUID NOT NULL REFERENCES events(id),
    name VARCHAR(150) NOT NULL,
    display_order INT NOT NULL DEFAULT 0,
    status VARCHAR(20) NOT NULL DEFAULT 'DRAFT',
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    deleted_at TIMESTAMPTZ,
    CONSTRAINT ck_ticket_types_status CHECK (status IN ('DRAFT','PUBLISHED'))
);
CREATE INDEX ix_ticket_types_event_id ON ticket_types(event_id);

CREATE TABLE batches (
    id UUID PRIMARY KEY,
    ticket_type_id UUID NOT NULL REFERENCES ticket_types(id),
    name VARCHAR(150) NOT NULL,
    sequence INT NOT NULL,
    price NUMERIC(12,2) NOT NULL,
    quantity_total INT NOT NULL,
    quantity_available INT NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'SCHEDULED',
    starts_at TIMESTAMPTZ,
    ends_at TIMESTAMPTZ,
    sold_out_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT ck_batches_status CHECK (status IN ('SCHEDULED','ACTIVE','SOLD_OUT','CLOSED')),
    CONSTRAINT ux_batches_ticket_type_sequence UNIQUE (ticket_type_id, sequence)
);
CREATE INDEX ix_batches_ticket_type_id ON batches(ticket_type_id);
-- garante no máximo 1 lote ACTIVE por tipo de ingresso
CREATE UNIQUE INDEX ux_batches_active_per_ticket_type ON batches(ticket_type_id) WHERE status = 'ACTIVE';
