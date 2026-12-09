package com.iflytek.skillhub.service;

import com.iflytek.skillhub.dto.SkillEvalDtos.*;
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
                mock(AuditLogService.class), new SkillEvalHookProperties());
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
                mock(AuditLogService.class), new SkillEvalHookProperties());
        Skill skill = new Skill(10L, "demo", "owner", SkillVisibility.PRIVATE);
        when(skills.findById(1L)).thenReturn(Optional.of(skill));
        when(policy.isResponsible(skill, "owner")).thenReturn(true);
        when(versions.findById(2L)).thenReturn(Optional.of(new SkillVersion(1L, "1.0.0", "owner")));
        PlatformPrincipal token = new PlatformPrincipal("owner", "Owner", null, null, "api_token", Set.of(), Set.of("skill:manage"));
        PlatformPrincipal other = new PlatformPrincipal("other", "Other", null, null, "api_token", Set.of("SUPER_ADMIN"), Set.of("skill:manage"));
        assertDoesNotThrow(() -> service.get(1, 2, token, Map.of()));
        verify(policy).assertCanWrite(skill, "owner", Set.of());
        assertThrows(DomainForbiddenException.class, () -> service.get(1, 2, other, Map.of()));
        assertThrows(DomainForbiddenException.class, () -> service.define(1, 2, token, Map.of(), definition, null));
    }

    private ImportReport report(String id, int repeats, int baseline, int skill) {
        return new ImportReport(UUID.randomUUID(), suite.id(), "codex", "test-model", "promptfoo",
                List.of(new CaseResult(id, repeats, baseline, skill)));
    }
}
