package com.iflytek.skillhub.dto;

import java.util.List;
import java.util.UUID;
import java.time.Instant;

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
    public record Overview(Suite suite, List<Report> reports) {}
}
