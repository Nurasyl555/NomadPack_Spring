ALTER TABLE account ADD COLUMN display_name TEXT;
ALTER TABLE account ADD COLUMN created_at TIMESTAMPTZ NOT NULL DEFAULT now();
CREATE INDEX idx_account_created_at ON account (created_at, id);
