ALTER TABLE events ADD COLUMN ends_at TIMESTAMPTZ;
ALTER TABLE events ADD COLUMN ended_at TIMESTAMPTZ;
CREATE INDEX ix_events_ends_at ON events(ends_at) WHERE ended_at IS NULL;
