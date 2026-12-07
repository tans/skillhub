package com.iflytek.skillhub.dto;

import java.util.List;
import java.util.UUID;
import java.time.Instant;
import com.fasterxml.jackson.databind.JsonNode;

public final class SkillEvalDtos {
    private SkillEvalDtos() {}

    public record Case(String id, String prompt, List<String> acceptance, List<String> forbidden) {}
    public record Definition(List<Case> cases) {}
    public record Suite(UUID id, Definition definition, Instant createdAt) {}
    public record CaseResult(String caseId, Integer repeats, Integer baselinePassed, Integer skillPassed) {}
    public record ImportReport(UUID reportId, UUID suiteId, String agent, String model, String engine,
                               List<CaseResult> cases) {}
    public record Report(UUID id, UUID suiteId, String agent, String model, String engine,
                         List<CaseResult> cases, Instant createdAt) {}
    public record Run(UUID eventId, Long skillId, Long versionId, String skillVersion,
                      String versionStatus, String manifestSha256, String status,
                      String evaluationSkill, String evaluationSkillVersion, String suiteRef,
                      String suiteVersion, String agentId, String runtimeId, String model,
                      Double score, String summary, String multicaIssueId, JsonNode report,
                      String hookStatus, Integer hookAttempts, String hookLastErrorCode,
                      Instant startedAt, Instant finishedAt, Instant createdAt, Instant updatedAt) {}
    public record RunUpdate(String status, String evaluationSkill, String evaluationSkillVersion,
                            String suiteRef, String suiteVersion, String agentId, String runtimeId,
                            String model, Double score, String summary, String multicaIssueId,
                            Instant startedAt, Instant finishedAt, JsonNode report) {}
    public record Overview(Suite suite, List<Report> reports, List<Run> runs) {}
}
