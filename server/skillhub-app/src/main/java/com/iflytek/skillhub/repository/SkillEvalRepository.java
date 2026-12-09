package com.iflytek.skillhub.repository;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.iflytek.skillhub.dto.SkillEvalDtos.*;
import com.iflytek.skillhub.domain.event.SkillEvaluationRequestedEvent;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/** Downstream version-scoped Eval read/write model; parameterized SQL, no executable content. */
@Repository
public class SkillEvalRepository {
    private final JdbcTemplate jdbc;
    private final ObjectMapper mapper;

    public SkillEvalRepository(JdbcTemplate jdbc, ObjectMapper mapper) {
        this.jdbc = jdbc;
        this.mapper = mapper;
    }

    public Suite latest(long versionId) {
        return jdbc.query("""
                SELECT id, definition, created_at FROM skill_eval_suite
                WHERE version_id = ? ORDER BY created_at DESC, id DESC LIMIT 1
                """, (rs, n) -> new Suite(rs.getObject("id", UUID.class),
                    decode(rs.getString("definition"), Definition.class),
                    rs.getTimestamp("created_at").toInstant()), versionId)
                .stream().findFirst().orElse(null);
    }

    public void insertSuite(UUID id, long versionId, Definition definition, String actor) {
        jdbc.update("INSERT INTO skill_eval_suite(id, version_id, definition, created_by) VALUES (?, ?, CAST(? AS jsonb), ?)",
                id, versionId, encode(definition), actor);
    }

    public List<Report> reports(UUID suiteId) {
        return jdbc.query("""
                SELECT id, suite_id, report, created_at FROM skill_eval_report
                WHERE suite_id = ? ORDER BY created_at DESC, id DESC LIMIT 50
                """, (rs, n) -> {
                    ImportReport data = decode(rs.getString("report"), ImportReport.class);
                    return new Report(rs.getObject("id", UUID.class), rs.getObject("suite_id", UUID.class),
                            data.agent(), data.model(), data.engine(), data.cases(),
                            rs.getTimestamp("created_at").toInstant());
                }, suiteId);
    }

    public boolean insertReport(ImportReport report, String actor) {
        return jdbc.update("""
                INSERT INTO skill_eval_report(id, suite_id, report, created_by)
                VALUES (?, ?, CAST(? AS jsonb), ?) ON CONFLICT (id) DO NOTHING
                """, report.reportId(), report.suiteId(), encode(report), actor) == 1;
    }

    public void insertRun(SkillEvaluationRequestedEvent event, boolean hookEnabled) {
        jdbc.update("""
                INSERT INTO skill_eval_run(event_id, skill_id, version_id, namespace_id, namespace_slug,
                    skill_slug, skill_version, version_status, manifest_sha256, submitted_by,
                    hook_ready, hook_last_error_code, report)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, CAST(? AS jsonb))
                ON CONFLICT (event_id) DO NOTHING
                """, event.eventId(), event.skillId(), event.versionId(), event.namespaceId(),
                event.namespaceSlug(), event.skillSlug(), event.version(), event.versionStatus(),
                event.manifestSha256(), event.submittedBy(), event.ready(), hookEnabled ? null : "HOOK_DISABLED",
                encode(Map.of("staticReview", event.staticReview())));
    }

    public void markReady(long versionId) {
        jdbc.update("""
                UPDATE skill_eval_run SET hook_ready = TRUE,
                    status = CASE WHEN status = 'SKIPPED' AND hook_ready = FALSE THEN 'PENDING' ELSE status END,
                    summary = CASE WHEN status = 'SKIPPED' AND hook_ready = FALSE THEN NULL ELSE summary END,
                    finished_at = CASE WHEN status = 'SKIPPED' AND hook_ready = FALSE THEN NULL ELSE finished_at END,
                    updated_at = now()
                WHERE version_id = ?
                """, versionId);
    }

    public void blockRun(long versionId, String reasonCode) {
        jdbc.update("""
                UPDATE skill_eval_run SET status = 'SKIPPED', summary = ?, finished_at = now(), updated_at = now()
                WHERE version_id = ? AND status = 'PENDING' AND hook_ready = FALSE
                """, reasonCode, versionId);
    }

    public List<Run> runs(long versionId) {
        return jdbc.query("""
                SELECT *, CASE WHEN status = 'SKIPPED' AND hook_ready = FALSE THEN 'BLOCKED'
                    WHEN hook_ready = FALSE THEN 'SCAN_PENDING'
                    WHEN hook_delivered_at IS NOT NULL THEN 'DELIVERED'
                    WHEN hook_last_error_code = 'HOOK_DISABLED' THEN 'DISABLED'
                    WHEN hook_last_error_code IS NOT NULL THEN 'RETRYING' ELSE 'PENDING' END AS hook_status
                FROM skill_eval_run WHERE version_id = ? ORDER BY created_at DESC, event_id DESC LIMIT 50
                """, (rs, n) -> mapRun(rs), versionId);
    }

    public Run findRun(UUID eventId) {
        return jdbc.query("""
                SELECT *, CASE WHEN status = 'SKIPPED' AND hook_ready = FALSE THEN 'BLOCKED'
                    WHEN hook_ready = FALSE THEN 'SCAN_PENDING'
                    WHEN hook_delivered_at IS NOT NULL THEN 'DELIVERED'
                    WHEN hook_last_error_code = 'HOOK_DISABLED' THEN 'DISABLED'
                    WHEN hook_last_error_code IS NOT NULL THEN 'RETRYING' ELSE 'PENDING' END AS hook_status
                FROM skill_eval_run WHERE event_id = ?
                """, (rs, n) -> mapRun(rs), eventId).stream().findFirst().orElse(null);
    }

    public List<HookRun> claimHooks(Instant now, int batchSize) {
        return jdbc.query("""
                WITH picked AS (
                    SELECT event_id FROM skill_eval_run WHERE hook_ready = TRUE AND hook_delivered_at IS NULL
                      AND hook_last_error_code IS DISTINCT FROM 'HOOK_DISABLED'
                      AND hook_next_attempt_at <= ? AND (hook_claimed_until IS NULL OR hook_claimed_until < ?)
                    ORDER BY hook_next_attempt_at, created_at LIMIT ? FOR UPDATE SKIP LOCKED
                )
                UPDATE skill_eval_run r SET hook_claimed_until = ?, hook_attempts = hook_attempts + 1,
                    hook_last_error_code = NULL
                FROM picked WHERE r.event_id = picked.event_id
                RETURNING r.event_id, r.skill_id, r.version_id, r.namespace_id, r.namespace_slug,
                    r.skill_slug, r.skill_version, r.version_status, r.manifest_sha256, r.submitted_by,
                    r.created_at, r.hook_attempts, r.report -> 'staticReview' AS static_review
                """, (rs, n) -> new HookRun(rs.getObject("event_id", UUID.class), rs.getLong("skill_id"),
                    rs.getLong("version_id"), rs.getLong("namespace_id"), rs.getString("namespace_slug"),
                    rs.getString("skill_slug"), rs.getString("skill_version"), rs.getString("version_status"),
                    rs.getString("manifest_sha256"), rs.getString("submitted_by"),
                    rs.getTimestamp("created_at").toInstant(), rs.getInt("hook_attempts"),
                    decode(rs.getString("static_review"), JsonNode.class)), Timestamp.from(now), Timestamp.from(now),
                batchSize, Timestamp.from(now.plusSeconds(30)));
    }

    public void hookDelivered(UUID eventId, Instant deliveredAt) {
        jdbc.update("UPDATE skill_eval_run SET hook_delivered_at = ?, hook_claimed_until = NULL, "
                + "hook_last_error_code = NULL, updated_at = now() WHERE event_id = ?",
                Timestamp.from(deliveredAt), eventId);
    }

    public void hookRetry(UUID eventId, Instant nextAttemptAt, String errorCode) {
        jdbc.update("UPDATE skill_eval_run SET hook_next_attempt_at = ?, hook_claimed_until = NULL, "
                + "hook_last_error_code = ?, updated_at = now() WHERE event_id = ?",
                Timestamp.from(nextAttemptAt), errorCode, eventId);
    }

    public int updateRun(UUID eventId, RunUpdate update, String reportJson, Instant finishedAt) {
        return jdbc.update("""
                UPDATE skill_eval_run SET status = ?, evaluation_skill = COALESCE(?, evaluation_skill),
                    evaluation_skill_version = COALESCE(?, evaluation_skill_version), suite_ref = COALESCE(?, suite_ref),
                    suite_version = COALESCE(?, suite_version), agent_id = COALESCE(?, agent_id),
                    runtime_id = COALESCE(?, runtime_id), model = COALESCE(?, model), score = COALESCE(?, score),
                    summary = COALESCE(?, summary), multica_issue_id = COALESCE(?, multica_issue_id),
                    report = CASE WHEN ?::jsonb = '{}'::jsonb THEN report
                        ELSE (?::jsonb - 'staticReview') || jsonb_strip_nulls(jsonb_build_object('staticReview', report -> 'staticReview')) END,
                    started_at = COALESCE(?, started_at), finished_at = COALESCE(?, finished_at), updated_at = now()
                WHERE event_id = ? AND (status = ?
                    OR (status = 'PENDING' AND ? IN ('RUNNING', 'PASSED', 'FAILED', 'ERROR', 'SKIPPED'))
                    OR (status = 'RUNNING' AND ? IN ('PASSED', 'FAILED', 'ERROR', 'SKIPPED')))
                """, update.status(), update.evaluationSkill(), update.evaluationSkillVersion(), update.suiteRef(),
                update.suiteVersion(), update.agentId(), update.runtimeId(), update.model(), update.score(),
                update.summary(), update.multicaIssueId(), reportJson, reportJson, timestamp(update.startedAt()),
                timestamp(finishedAt), eventId, update.status(), update.status(), update.status());
    }

    private Run mapRun(java.sql.ResultSet rs) throws java.sql.SQLException {
        JsonNode report;
        try { report = mapper.readTree(rs.getString("report")); }
        catch (Exception exception) { report = mapper.createObjectNode(); }
        double scoreValue = rs.getDouble("score");
        Double score = rs.wasNull() ? null : scoreValue;
        return new Run(rs.getObject("event_id", UUID.class), rs.getLong("skill_id"), rs.getLong("version_id"),
                rs.getString("skill_version"), rs.getString("version_status"), rs.getString("manifest_sha256"),
                rs.getString("status"), rs.getString("evaluation_skill"), rs.getString("evaluation_skill_version"),
                rs.getString("suite_ref"), rs.getString("suite_version"), rs.getString("agent_id"),
                rs.getString("runtime_id"), rs.getString("model"), score, rs.getString("summary"),
                rs.getString("multica_issue_id"), report, rs.getString("hook_status"), rs.getInt("hook_attempts"),
                rs.getString("hook_last_error_code"), instant(rs.getTimestamp("started_at")),
                instant(rs.getTimestamp("finished_at")), instant(rs.getTimestamp("created_at")),
                instant(rs.getTimestamp("updated_at")));
    }

    private static Timestamp timestamp(Instant value) { return value == null ? null : Timestamp.from(value); }
    private static Instant instant(Timestamp value) { return value == null ? null : value.toInstant(); }

    public record HookRun(UUID eventId, Long skillId, Long versionId, Long namespaceId, String namespaceSlug,
                          String skillSlug, String version, String versionStatus, String manifestSha256,
                          String submittedBy, Instant createdAt, int attempts, JsonNode staticReview) {}

    private String encode(Object value) {
        try { return mapper.writeValueAsString(value); }
        catch (Exception e) { throw new IllegalStateException("Cannot encode evaluation", e); }
    }

    private <T> T decode(String value, Class<T> type) {
        if (value == null) return null;
        try { return mapper.readValue(value, type); }
        catch (Exception e) { throw new IllegalStateException("Cannot decode evaluation", e); }
    }
}
