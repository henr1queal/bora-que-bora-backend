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
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    deleted_at TIMESTAMPTZ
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

-- equipe da produtora autorizada a validar ingresso na portaria (dono já tem acesso via companies.owner_user_id)
CREATE TABLE company_members (
    id UUID PRIMARY KEY,
    company_id UUID NOT NULL REFERENCES companies(id),
    email VARCHAR(255) NOT NULL,
    user_id UUID REFERENCES users(id),
    role VARCHAR(20) NOT NULL DEFAULT 'STAFF',
    status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT ck_company_members_role CHECK (role IN ('STAFF')),
    CONSTRAINT ck_company_members_status CHECK (status IN ('PENDING','ACTIVE')),
    CONSTRAINT ux_company_members_company_email UNIQUE (company_id, email)
);
CREATE INDEX ix_company_members_email ON company_members(email);
CREATE INDEX ix_company_members_user_id ON company_members(user_id);

-- um registro por unidade comprada (Order.quantity vira N Tickets) — gerado quando o worker-bookings
-- confirma o pagamento (evento Kafka order-paid). "code" é o valor codificado no QR do ingresso.
CREATE TABLE tickets (
    id UUID PRIMARY KEY,
    order_id UUID NOT NULL,
    event_id UUID NOT NULL REFERENCES events(id),
    ticket_type_id UUID NOT NULL REFERENCES ticket_types(id),
    batch_id UUID NOT NULL,
    buyer_user_id UUID NOT NULL REFERENCES users(id),
    sequence_in_order INT NOT NULL,
    code VARCHAR(32) NOT NULL,
    buyer_cpf_cnpj VARCHAR(20),
    status VARCHAR(20) NOT NULL DEFAULT 'VALID',
    used_at TIMESTAMPTZ,
    used_by_user_id UUID REFERENCES users(id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT ck_tickets_status CHECK (status IN ('VALID','USED','CANCELLED')),
    CONSTRAINT ux_tickets_order_sequence UNIQUE (order_id, sequence_in_order),
    CONSTRAINT ux_tickets_code UNIQUE (code)
);
CREATE INDEX ix_tickets_order_id ON tickets(order_id);
CREATE INDEX ix_tickets_event_id ON tickets(event_id);
CREATE INDEX ix_tickets_buyer_user_id ON tickets(buyer_user_id);

-- associa um CompanyMember a um evento específico — sem isso, qualquer membro ACTIVE da empresa
-- poderia validar ingresso de qualquer evento dela (o que já foi sinalizado como vulnerabilidade).
CREATE TABLE event_staff (
    id UUID PRIMARY KEY,
    event_id UUID NOT NULL REFERENCES events(id),
    company_member_id UUID NOT NULL REFERENCES company_members(id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT ux_event_staff_event_member UNIQUE (event_id, company_member_id)
);
CREATE INDEX ix_event_staff_event_id ON event_staff(event_id);
CREATE INDEX ix_event_staff_company_member_id ON event_staff(company_member_id);
