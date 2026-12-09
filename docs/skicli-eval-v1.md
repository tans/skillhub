# SkillHub upload evaluation automation

This extends the existing version-scoped Skill Eval V1 with a TRACE-inspired static documentation review and an optional Multica upload hook.

## Static review

At upload time SkillHub checks the submitted metadata and `SKILL.md` text for documentation signals covering Trust, Reliability, Adaptability, Convention and Effectiveness. Each present signal contributes evenly to its dimension score out of 5. The overall score is the mean of the five dimensions. The report records the rubric ID (`trace-static-v1`) and every individual signal so future rubrics can add their own versioned data. This check does not execute package content and does not establish runtime quality, safety or publication eligibility. It is a triage aid for a human reviewer.

The Eval tab renders a five-axis overview, per-dimension scores and individual detected/missing signals. The static report is stored in the same extensible JSON report as later Skill and Harness evaluations.

## Flow

1. Each ordinary user Skill upload creates a private evaluation run for its exact skill version and records the SHA-256 of that version's file manifest.
2. If security scanning is disabled, the run is immediately hook-ready. If scanning is enabled, `SecurityScanService` marks the run ready only after the current scan returns `SAFE`. Unsafe, failed, stale or undispatched scan attempts do not start an agent. Existing GitHub sync, Suite and Bundle flows do not create these automatic runs.
3. A scheduled dispatcher sends ready runs to the configured Multica webhook. It signs the exact UTF-8 JSON body using HMAC-SHA256 and sends `X-SkillHub-Signature`, `X-SkillHub-Event-Id` and `Idempotency-Key`. Delivery state, attempts and bounded error codes are persisted on the run row. Multica uses the idempotency key to reuse the same run on retries and creates the Eval issue assigned to Harness.
4. The webhook payload contains the exact `skillId`, `versionId`, version, manifest hash, SkillHub result callback URL and `eventId`. Harness resolves the precise version, verifies its manifest, loads a version-scoped Skill Eval suite, runs the configured evaluation Skill and submits results to the callback. It must not fetch `latest` for the dispatched input.
5. The callback updates the private run, linked Multica issue, agent/runtime/model, suite reference/version, score, summary and a general JSON report. The existing Eval tab displays manual baseline reports and automatic runs for the selected version, including hook delivery state, agent details and report JSON. Manual suite/report import remains supported.

## Callback

`PUT /api/v1/skill-evals/{skillId}/{versionId}/runs/{eventId}` accepts the same HMAC header. The callback verifies that all three identifiers match the stored run. Its shared HMAC secret authenticates the runner. Valid run states progress from `PENDING` to `RUNNING` and then one terminal state. Repeated updates in the same state are idempotent. The report is limited to 200 KB JSON object data and can carry arbitrary evaluator-defined metrics, sections, case results, evidence summaries and artifact references.

Example callback body:

```json
{
  "status": "PASSED",
  "evaluationSkill": "@team/skill-eval-judge",
  "evaluationSkillVersion": "1.3.0",
  "suiteRef": "@team/medical-device-suite",
  "suiteVersion": "2.1.0",
  "agentId": "codex-reviewer",
  "runtimeId": "codex-server",
  "model": "provider/model",
  "score": 0.91,
  "summary": "Evidence coverage passed; one open question remains.",
  "multicaIssueId": "JAI-123",
  "report": {
    "summary": "...",
    "metrics": { "accuracy": 0.94, "evidenceCoverage": 0.86 },
    "sections": [{ "id": "safety", "title": "Safety checks", "content": "..." }],
    "agents": [{ "agentId": "dsh-reviewer", "score": 0.88, "evidence": [] }],
    "cases": [{ "caseId": "md-001", "status": "PASSED", "score": 1.0 }],
    "artifacts": [{ "name": "report.json", "url": "https://reports.example/report.json", "sha256": "..." }],
    "rubricVersion": "medical-device-v1"
  }
}
```

## Multica automation

The workspace has an active `create_issue` autopilot for uploaded Skill static reviews, assigned to the DSH runner in the SkillHub project. Its generic webhook trigger is labeled `skillhub-upload-static-eval`. Configure the SkillHub hook endpoint using the Multica server base URL and that trigger's private token URL. The token is available from the Multica autopilot trigger configuration and must remain in secret storage.

The autopilot creates a visible review issue per event and asks the runner to use only the static report payload. It must not execute uploaded code or treat heuristic signal matches as a certification. Delivery uses `Idempotency-Key: eventId`. The static report is already persisted in SkillHub and displayed in the Eval tab. For this first version, the runner posts its human-review summary to the Multica issue. The signed result callback remains available for future Harness evaluations.

## Configuration

Set these environment variables on SkillHub to enable hook dispatch:

```text
SKILLHUB_SKILL_EVAL_HOOK_ENABLED=true
SKILLHUB_SKILL_EVAL_HOOK_ENDPOINT=<Multica autopilot webhook URL>
SKILLHUB_SKILL_EVAL_HOOK_RESULT_ENDPOINT=https://skillhub.example.com/api/v1/skill-evals/{skillId}/{versionId}/runs/{eventId}
SKILLHUB_SKILL_EVAL_HOOK_SIGNING_SECRET=<at least 32 random characters>
```

Keep the Multica webhook URL and signing secret in deployment secret storage. The production SkillHub backend must be upgraded with the Jai migration before these settings can take effect. The first static-review autopilot uses the payload's precomputed documentation signals and creates a human-review issue. Later Harness autopilots may load version-scoped evaluation Skills and suites from their project configuration and report through `resultEndpoint`. Provide the signing secret to a callback runner only when that runner is configured to call the result endpoint.

Suggested Multica autopilot description:

```text
Handle one uploaded Skill version evaluation. Read the webhook trigger payload and use its exact skillId, versionId, namespace, skill, version and manifestSha256. Fetch and verify that immutable version. Read the configured evaluator Skill list and suite references from this project/autopilot context. Run each requested evaluation Skill with the configured Harness agents and preserve independent results and disagreements. Report status, evaluator Skill references, suite references, agent/runtime/model, score, summary, Multica issue ID and an extensible JSON report to resultEndpoint. Sign the exact JSON request body with HMAC-SHA256 using the configured runner secret and X-SkillHub-Signature. Do not publish or change SkillHub version state.
```

The project/autopilot context can add, remove or reorder evaluator Skills without changing the hook payload or SkillHub database schema. Put per-evaluator details in `report.sections`, `report.agents`, `report.cases` and `report.metrics`, retaining evaluator identifiers and rubric versions.

When hooks are disabled, uploads still create a visible run in the Eval tab with status `PENDING` and delivery status `DISABLED`. Runs waiting for scan are shown as `SCAN_PENDING`. Failed or unsafe scans are shown as `BLOCKED` with a bounded reason code.

## Extensible report view

The Eval tab renders standard run metadata and recognizes common report sections such as `summary`, `metrics`, `sections`, `agents`, `cases` and `artifacts`. Additional keys are preserved and shown in a raw structured section, so Multica can add different evaluation Skills and rubrics without changing the storage schema. Artifact links are limited to HTTP(S). Store large reports in controlled object storage and include access-controlled URLs, hashes and names. Do not place credentials, raw production inputs or sensitive traces in reports.

Automatic reports are self-reported runner data, not certification and not an automatic publish gate. Existing SkillHub review and publication workflows remain the human release decision point.

## Platform administrator access

`SUPER_ADMIN`, `SKILL_ADMIN` and `USER_ADMIN` can discover, resolve and download published skills across namespaces, including private and unindexed skills. Their API tokens need `skill:read`. These roles can read versioned Eval data and submit Eval reports with a `skill:read` token. Creating Eval suites remains a browser administrator/maintainer action. Updating automatic Eval runs continues to require the configured HMAC signature.
