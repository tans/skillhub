package com.iflytek.skillhub.service;

import com.iflytek.skillhub.dto.SkillEvalDtos.*;
import com.iflytek.skillhub.domain.shared.exception.DomainBadRequestException;
import org.junit.jupiter.api.Test;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

class SkillEvalValidationTest {
    private final Case example = new Case("sample", "Summarize this", List.of("accurate"), List.of("invented facts"));
    private final Definition definition = new Definition(List.of(example));
    private final Suite suite = new Suite(UUID.randomUUID(), definition, Instant.now());

    @Test void acceptsValidPairedRuns() {
        assertDoesNotThrow(() -> SkillEvalAppService.validateDefinition(definition));
        assertDoesNotThrow(() -> SkillEvalAppService.validateReport(suite, report("sample", 3, 1, 3)));
    }
    @Test void rejectsDuplicateCasesAndInvalidCounts() {
        assertThrows(DomainBadRequestException.class, () -> SkillEvalAppService.validateDefinition(new Definition(List.of(example, example))));
        assertThrows(DomainBadRequestException.class, () -> SkillEvalAppService.validateReport(suite, report("sample", 3, 1, 4)));
        assertThrows(DomainBadRequestException.class, () -> SkillEvalAppService.validateReport(suite, report("other", 3, 1, 3)));
        assertThrows(DomainBadRequestException.class, () -> SkillEvalAppService.validateReport(suite,
                new ImportReport(UUID.randomUUID(), UUID.randomUUID(), "codex", "test-model", "promptfoo", List.of(new CaseResult("sample", 3, 1, 3)))));
    }
    private ImportReport report(String id, int repeats, int baseline, int skill) {
        return new ImportReport(UUID.randomUUID(), suite.id(), "codex", "test-model", "promptfoo",
                List.of(new CaseResult(id, repeats, baseline, skill)));
    }
}
