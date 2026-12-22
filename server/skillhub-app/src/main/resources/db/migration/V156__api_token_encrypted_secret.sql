ALTER TABLE api_token ADD COLUMN encrypted_secret VARCHAR(256);
ALTER TABLE api_token ADD COLUMN default_managed BOOLEAN NOT NULL DEFAULT FALSE;
CREATE UNIQUE INDEX uq_api_token_managed_default_user ON api_token (user_id) WHERE default_managed;
