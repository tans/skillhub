# Skill evaluation V1

This is an opt-in maintainer workspace, separate from security scanning and publishing. Use the existing skill/version selector and Eval tab. A suite contains 1–50 cases, each with a unique ID, task prompt, acceptance and forbidden criteria. Creating a definition creates an immutable revision. The view displays only the latest revision and its latest 50 reports; older rows remain persisted. Deleting a skill version cascades its eval rows.

## API

Session-authenticated maintainers only; same owner/admin and write policy as existing skill management. Browser mutations use CSRF. API tokens with skill:manage may GET the overview and POST reports only for skills they own and can currently maintain. Definition changes remain session-only. Token callers cannot use administrative role overrides.

- GET /api/v1/skill-evals/{skillId}/{versionId}
- POST /api/v1/skill-evals/{skillId}/{versionId}/definition: {"cases":[{"id":"sample","prompt":"Summarize fixture","acceptance":["Preserve facts"],"forbidden":["Invent facts"]}]}
- POST /api/v1/skill-evals/{skillId}/{versionId}/reports: {"reportId":"<UUID>","suiteId":"<current suite UUID>","agent":"codex","model":"example-model","engine":"promptfoo","cases":[{"caseId":"sample","repeats":3,"baselinePassed":1,"skillPassed":2}]}

A report must contain every case exactly once, with paired counts in 1–20 repetitions per case. Reject duplicate report IDs and stale suite IDs. No raw traces, outputs, credentials or attachments are stored. A submitted report is not proof of independent execution or skill certification. The skill gain is the difference of aggregate execution-weighted pass rates, in percentage points.

## Acceptance

1. On an isolated registry, sign in as a skill maintainer, choose a concrete version, open Eval and save a synthetic definition.
2. Copy the suite JSON. Run a paired evaluation locally against the same model, fixtures and permissions with and without the skill. Import the resulting summary.
3. Reload; verify baseline, skill pass rate and lift, and select another version to check isolation.
4. Verify anonymous users, unrelated users, unscoped bearer tokens, non-owner bearer tokens, mismatched skill/version and invalid/duplicate reports are denied. Change the definition and verify stale reports cannot be added.
5. Run make test-backend-app, make typecheck-web, make lint-web, make test-frontend and make generate-api against the isolated backend. Generated OpenAPI types are not manually edited. Verify Flyway upgrade and clean install.

No automatic release gate, trusted runner, public leaderboard in V1. Do not use production secrets or unapproved business data. Use an isolated runner with only necessary tools and approvals.

CLI transfer: use `skicli eval pull` and `skicli eval upload` with exact coordinate/version or numeric IDs shown in the Eval tab. Compare reports using identical suites and equivalent fixtures, judges and repetitions. Agent/model/engine are self-reported; native CLI execution remains Codex-only. Test scoped owner, missing scope, non-owner, removed TEAM owner, mismatched version and denied definition mutations before release.
