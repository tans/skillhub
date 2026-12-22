-- Jai-only repeatable; never reserve an upstream Flyway V number.
ALTER TABLE api_token ADD COLUMN IF NOT EXISTS encrypted_secret VARCHAR(256);
ALTER TABLE api_token ADD COLUMN IF NOT EXISTS default_managed BOOLEAN NOT NULL DEFAULT FALSE;
CREATE UNIQUE INDEX IF NOT EXISTS uq_api_token_managed_default_user ON api_token (user_id) WHERE default_managed;

