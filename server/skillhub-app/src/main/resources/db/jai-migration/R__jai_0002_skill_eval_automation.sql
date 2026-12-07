-- Persist upload-triggered evaluations alongside the existing manual suite/report model.
CREATE TABLE IF NOT EXISTS skill_eval_run (
    event_id UUID PRIMARY KEY,
    skill_id BIGINT NOT NULL,
    version_id BIGINT NOT NULL REFERENCES skill_version(id) ON DELETE CASCADE,
    namespace_id BIGINT NOT NULL,
    namespace_slug VARCHAR(128) NOT NULL,
    skill_slug VARCHAR(128) NOT NULL,
    skill_version VARCHAR(64) NOT NULL,
    version_status VARCHAR(20) NOT NULL,
    manifest_sha256 VARCHAR(64) NOT NULL,
    submitted_by VARCHAR(128) NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    evaluation_skill VARCHAR(255),
    evaluation_skill_version VARCHAR(128),
    suite_ref VARCHAR(255),
    suite_version VARCHAR(128),
    agent_id VARCHAR(255),
    runtime_id VARCHAR(255),
    model VARCHAR(255),
    score NUMERIC(12, 4),
    summary TEXT,
    multica_issue_id VARCHAR(128),
    report JSONB NOT NULL DEFAULT '{}'::jsonb,
    started_at TIMESTAMPTZ,
    finished_at TIMESTAMPTZ,
    hook_attempts INTEGER NOT NULL DEFAULT 0,
    hook_ready BOOLEAN NOT NULL DEFAULT FALSE,
    hook_next_attempt_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    hook_claimed_until TIMESTAMPTZ,
    hook_delivered_at TIMESTAMPTZ,
    hook_last_error_code VARCHAR(128),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX IF NOT EXISTS idx_skill_eval_run_version_created
    ON skill_eval_run (version_id, created_at DESC, event_id);
CREATE INDEX IF NOT EXISTS idx_skill_eval_run_hook_pending
    ON skill_eval_run (hook_next_attempt_at, created_at)
    WHERE hook_delivered_at IS NULL;
