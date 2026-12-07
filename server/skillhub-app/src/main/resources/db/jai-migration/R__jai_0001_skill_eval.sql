-- Jai migrations use descriptive repeatables outside the upstream V sequence.
-- Evaluator definitions and self-reported summaries stay private and version-specific.
CREATE TABLE IF NOT EXISTS skill_eval_suite (
    id UUID PRIMARY KEY,
    version_id BIGINT NOT NULL REFERENCES skill_version(id) ON DELETE CASCADE,
    definition JSONB NOT NULL,
    created_by VARCHAR(128) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX IF NOT EXISTS idx_skill_eval_suite_version ON skill_eval_suite(version_id, created_at DESC, id);
CREATE TABLE IF NOT EXISTS skill_eval_report (
    id UUID PRIMARY KEY,
    suite_id UUID NOT NULL REFERENCES skill_eval_suite(id) ON DELETE CASCADE,
    report JSONB NOT NULL,
    created_by VARCHAR(128) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX IF NOT EXISTS idx_skill_eval_report_suite ON skill_eval_report(suite_id, created_at DESC, id);
