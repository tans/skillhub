package com.iflytek.skillhub.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.iflytek.skillhub.dto.SkillEvalDtos.*;
import com.iflytek.skillhub.domain.skill.service.SkillQueryService;
import com.iflytek.skillhub.storage.ObjectStorageService;
import com.iflytek.skillhub.config.SkillEvalHookProperties;
import com.iflytek.skillhub.domain.shared.exception.DomainBadRequestException;
import com.iflytek.skillhub.domain.shared.exception.DomainForbiddenException;
import com.iflytek.skillhub.domain.shared.exception.DomainNotFoundException;
import com.iflytek.skillhub.auth.rbac.PlatformPrincipal;
import com.iflytek.skillhub.domain.skill.*;
import com.iflytek.skillhub.repository.SkillEvalRepository;
import com.iflytek.skillhub.domain.audit.AuditLogService;
import java.util.Map;
import java.util.Set;
import java.util.Optional;
import static org.mockito.Mockito.*;
import org.junit.jupiter.api.Test;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

class SkillEvalValidationTest {
    private final SkillQueryService skillQuery = mock(SkillQueryService.class);
    private final ObjectMapper mapper = new ObjectMapper();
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
    @Test void deniesAnonymousTokenAndUnrelatedActorAndMismatchedVersion() {
        SkillRepository skills = mock(SkillRepository.class);
        SkillVersionRepository versions = mock(SkillVersionRepository.class);
        SkillOwnerAccessPolicy policy = mock(SkillOwnerAccessPolicy.class);
        SkillEvalRepository repository = mock(SkillEvalRepository.class);
        SkillEvalAppService service = new SkillEvalAppService(skills, versions, policy, repository,
                mock(AuditLogService.class), new SkillEvalHookProperties(), skillQuery,
                mock(SkillFileRepository.class), mock(ObjectStorageService.class), mapper);
        doThrow(new DomainForbiddenException("error.forbidden")).when(skillQuery)
                .assertPublishedVersionReadable(eq(1L), eq(2L), nullable(String.class), eq(Map.of()));
        PlatformPrincipal token = new PlatformPrincipal("owner", "Owner", null, null, "api_token", Set.of("SUPER_ADMIN"));
        assertThrows(DomainForbiddenException.class, () -> service.get(1, 2, null, Map.of()));
        assertThrows(DomainForbiddenException.class, () -> service.get(1, 2, token, Map.of()));
        Skill skill = new Skill(10L, "demo", "owner", SkillVisibility.PRIVATE);
        when(skills.findById(1L)).thenReturn(Optional.of(skill));
        PlatformPrincipal other = new PlatformPrincipal("other", "Other", null, null, "local", Set.of());
        assertThrows(DomainForbiddenException.class, () -> service.get(1, 2, other, Map.of()));
        PlatformPrincipal owner = new PlatformPrincipal("owner", "Owner", null, null, "local", Set.of());
        assertThrows(DomainForbiddenException.class, () -> service.get(1, 2, owner, Map.of()));
        when(policy.isResponsible(skill, "owner")).thenReturn(true);
        when(versions.findById(2L)).thenReturn(Optional.of(new SkillVersion(3L, "1.0.0", "owner")));
        assertThrows(DomainNotFoundException.class, () -> service.get(1, 2, owner, Map.of()));
        verifyNoInteractions(repository);
    }

    @Test void scopedTokenCanReadOwnSuiteButCannotDefineOrReadOtherOwners() {
        SkillRepository skills = mock(SkillRepository.class);
        SkillVersionRepository versions = mock(SkillVersionRepository.class);
        SkillOwnerAccessPolicy policy = mock(SkillOwnerAccessPolicy.class);
        SkillEvalRepository repository = mock(SkillEvalRepository.class);
        SkillEvalAppService service = new SkillEvalAppService(skills, versions, policy, repository,
                mock(AuditLogService.class), new SkillEvalHookProperties(), skillQuery,
                mock(SkillFileRepository.class), mock(ObjectStorageService.class), mapper);
        Skill skill = new Skill(10L, "demo", "owner", SkillVisibility.PRIVATE);
        when(skills.findById(1L)).thenReturn(Optional.of(skill));
        when(policy.isResponsible(skill, "owner")).thenReturn(true);
        when(versions.findById(2L)).thenReturn(Optional.of(new SkillVersion(1L, "1.0.0", "owner")));
        PlatformPrincipal token = new PlatformPrincipal("owner", "Owner", null, null, "api_token", Set.of(), Set.of("skill:manage"));
        PlatformPrincipal other = new PlatformPrincipal("other", "Other", null, null, "api_token", Set.of(), Set.of("skill:manage"));
        doThrow(new DomainForbiddenException("error.forbidden")).when(skillQuery)
                .assertPublishedVersionReadable(1L, 2L, "other", Map.of());
        assertDoesNotThrow(() -> service.get(1, 2, token, Map.of()));
        verify(policy).assertCanWrite(skill, "owner", Set.of());
        assertThrows(DomainForbiddenException.class, () -> service.get(1, 2, other, Map.of()));
        assertThrows(DomainForbiddenException.class, () -> service.define(1, 2, token, Map.of(), definition, null));
    }

    @Test void publishedReviewOmitsPrivateEvaluationData() throws Exception {
        SkillEvalRepository repository = mock(SkillEvalRepository.class);
        SkillEvalAppService service = new SkillEvalAppService(mock(SkillRepository.class),
                mock(SkillVersionRepository.class), mock(SkillOwnerAccessPolicy.class), repository,
                mock(AuditLogService.class), new SkillEvalHookProperties(), skillQuery,
                mock(SkillFileRepository.class), mock(ObjectStorageService.class), mapper);
        var report = mapper.readTree("""
                {
                    "agentStaticReview": {"summary": "Clear instructions", "internal": "hidden"},
                    "artifacts": [{"url": "https://example.test/private"}]
                }
                """);
        when(repository.runs(2L)).thenReturn(List.of(new Run(UUID.randomUUID(), 1L, 2L, "1.0.0",
                "SCANNING", "manifest", "PASSED", null, null, "internal-suite", null,
                "agent", "runtime", "model", null, "private summary", "JAI-123", report,
                "DELIVERED", 1, null, null, Instant.now(), Instant.now(), Instant.now())));
        var overview = service.get(1, 2, null, Map.of());
        verify(skillQuery).assertPublishedVersionReadable(1L, 2L, null, Map.of());
        assertNull(overview.suite());
        assertTrue(overview.reports().isEmpty());
        var run = overview.runs().getFirst();
        assertNull(run.multicaIssueId());
        assertNull(run.summary());
        assertEquals(mapper.readTree("""
                {"agentStaticReview": {"summary": "Clear instructions"}}
                """), run.report());
        verify(repository, never()).latest(anyLong());
    }

    private ImportReport report(String id, int repeats, int baseline, int skill) {
        return new ImportReport(UUID.randomUUID(), suite.id(), "codex", "test-model", "promptfoo",
                List.of(new CaseResult(id, repeats, baseline, skill)));
    }
}
