package com.iflytek.skillhub.repository;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.iflytek.skillhub.dto.SkillEvalDtos.*;
import java.util.List;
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

    private String encode(Object value) {
        try { return mapper.writeValueAsString(value); }
        catch (Exception e) { throw new IllegalStateException("Cannot encode evaluation", e); }
    }

    private <T> T decode(String value, Class<T> type) {
        try { return mapper.readValue(value, type); }
        catch (Exception e) { throw new IllegalStateException("Cannot decode evaluation", e); }
    }
}
