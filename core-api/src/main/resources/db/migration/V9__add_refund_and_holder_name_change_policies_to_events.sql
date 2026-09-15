ALTER TABLE events ADD COLUMN refund_cutoff_hours INTEGER NOT NULL DEFAULT 48;
ALTER TABLE events ADD COLUMN holder_name_change_enabled BOOLEAN NOT NULL DEFAULT true;
ALTER TABLE events ADD COLUMN holder_name_change_cutoff_hours INTEGER;
