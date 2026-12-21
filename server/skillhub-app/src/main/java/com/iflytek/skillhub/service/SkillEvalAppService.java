package com.iflytek.skillhub.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.iflytek.skillhub.auth.rbac.PlatformPrincipal;
import com.iflytek.skillhub.config.SkillEvalHookProperties;
import com.iflytek.skillhub.domain.audit.AuditDetail;
import com.iflytek.skillhub.domain.audit.AuditLogService;
import com.iflytek.skillhub.domain.event.SkillEvaluationRequestedEvent;
import com.iflytek.skillhub.domain.event.SkillEvaluationReadyEvent;
import com.iflytek.skillhub.domain.namespace.NamespaceRole;
import com.iflytek.skillhub.domain.shared.exception.DomainBadRequestException;
import com.iflytek.skillhub.domain.shared.exception.DomainForbiddenException;
import com.iflytek.skillhub.domain.shared.exception.DomainNotFoundException;
import com.iflytek.skillhub.domain.skill.Skill;
import com.iflytek.skillhub.domain.skill.SkillOwnerAccessPolicy;
import com.iflytek.skillhub.domain.skill.SkillRepository;
import com.iflytek.skillhub.domain.skill.SkillVersionRepository;
import com.iflytek.skillhub.domain.skill.SkillFileRepository;
import com.iflytek.skillhub.domain.skill.service.SkillQueryService;
import com.iflytek.skillhub.storage.ObjectStorageService;
import java.io.IOException;
import java.io.UncheckedIOException;
import com.iflytek.skillhub.dto.SkillEvalDtos.*;
import com.iflytek.skillhub.repository.SkillEvalRepository;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.time.Instant;
import org.springframework.stereotype.Service;
import org.springframework.context.event.EventListener;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SkillEvalAppService {
    private final SkillRepository skills;
    private final SkillVersionRepository versions;
    private final SkillOwnerAccessPolicy ownerAccess;
    private final SkillEvalRepository evals;
    private final AuditLogService audit;
    private final SkillEvalHookProperties hookProperties;
    private final SkillQueryService skillQuery;
    private final SkillFileRepository files;
    private final ObjectStorageService storage;
    private final ObjectMapper mapper;

    public SkillEvalAppService(SkillRepository skills, SkillVersionRepository versions,
            SkillOwnerAccessPolicy ownerAccess, SkillEvalRepository evals, AuditLogService audit,
            SkillEvalHookProperties hookProperties, SkillQueryService skillQuery, SkillFileRepository files,
            ObjectStorageService storage, ObjectMapper mapper) {
        this.skills = skills;
        this.versions = versions;
        this.ownerAccess = ownerAccess;
        this.evals = evals;
        this.audit = audit;
        this.hookProperties = hookProperties;
        this.skillQuery = skillQuery;
        this.files = files;
        this.storage = storage;
        this.mapper = mapper;
    }

    @EventListener
    @Transactional
    public void onEvaluationRequested(SkillEvaluationRequestedEvent event) {
        evals.insertRun(event, hookProperties.isEnabled());
    }

    @EventListener
    @Transactional
    public void onEvaluationReady(SkillEvaluationReadyEvent event) {
        if (event.safe()) evals.markReady(event.versionId());
        else evals.blockRun(event.versionId(), event.reasonCode());
    }

    public void authorizeRunUpdate(long skillId, long versionId, PlatformPrincipal actor,
                                   Map<Long, NamespaceRole> memberships) {
        if (actor == null || !hasPlatformEvalAccess(actor.platformRoles() == null ? Set.of() : actor.platformRoles())) {
            throw new DomainForbiddenException("error.forbidden");
        }
        authorize(skillId, versionId, actor, memberships, false);
    }

    public void updateRun(long skillId, long versionId, UUID eventId, RunUpdate update) {
        Set<String> statuses = Set.of("PENDING", "RUNNING", "PASSED", "FAILED", "ERROR", "SKIPPED");
        if (update == null || update.status() == null || !statuses.contains(update.status())) throw invalid();
        String reportJson = "{}";
        if (update.report() != null) {
            if (!update.report().isObject() || update.report().toString().length() > 200_000) throw invalid();
            reportJson = update.report().toString();
        }
        requireRun(skillId, versionId, eventId);
        Instant finishedAt = update.finishedAt();
        if (finishedAt == null && Set.of("PASSED", "FAILED", "ERROR", "SKIPPED").contains(update.status())) {
            finishedAt = Instant.now();
        }
        if (evals.updateRun(eventId, update, reportJson, finishedAt) != 1) throw invalid();
    }

    @Transactional(readOnly = true)
    public Overview get(long skillId, long versionId, PlatformPrincipal actor, Map<Long, NamespaceRole> memberships) {
        if (actor != null) {
            try {
                authorize(skillId, versionId, actor, memberships, false);
                return overview(versionId);
            } catch (DomainForbiddenException ignored) {
                // A viewer may still read the published assessment.
            }
        }
        skillQuery.assertPublishedVersionReadable(skillId, versionId, actor == null ? null : actor.userId(), memberships);
        return new Overview(null, List.of(), evals.runs(versionId).stream().map(this::viewerRun).toList());
    }

    private Run viewerRun(Run run) {
        var report = mapper.createObjectNode();
        var staticReview = run.report().get("staticReview");
        if (staticReview != null) report.set("staticReview", staticReview);
        var review = run.report().path("agentStaticReview");
        var publicReview = mapper.createObjectNode();
        for (String field : List.of("summary", "strengths", "improvements")) {
            var value = review.path(field);
            if (value.isTextual()) publicReview.put(field, value.textValue());
        }
        if (!publicReview.isEmpty()) report.set("agentStaticReview", publicReview);
        return new Run(run.eventId(), run.skillId(), run.versionId(), run.skillVersion(),
                "PUBLISHED", run.manifestSha256(), run.status(), null, null, null, null, null, null, null,
                null, null, null, report, run.hookStatus(), null, null, null, run.finishedAt(), run.createdAt(), run.updatedAt());
    }

    public byte[] readRunInput(long skillId, long versionId, UUID eventId) {
        Run run = requireRun(skillId, versionId, eventId);
        if (!Set.of("PENDING", "DELIVERED", "RETRYING").contains(run.hookStatus())) {
            throw new DomainForbiddenException("error.forbidden");
        }
        // Multica tool output can be visible in the workspace issue.
        skillQuery.assertPublishedVersionReadable(skillId, versionId, null, Map.of());
        var file = files.findByVersionIdAndFilePath(versionId, "SKILL.md")
                .orElseThrow(() -> new DomainNotFoundException("error.skill.eval.run.notFound"));
        try (var input = storage.getObject(file.getStorageKey())) {
            return input.readNBytes(64 * 1024);
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    private Run requireRun(long skillId, long versionId, UUID eventId) {
        Run run = evals.findRun(eventId);
        if (run == null || run.skillId() != skillId || run.versionId() != versionId) {
            throw new DomainNotFoundException("error.skill.eval.run.notFound");
        }
        return run;
    }

    @Transactional
    public Overview define(long skillId, long versionId, PlatformPrincipal actor, Map<Long, NamespaceRole> memberships,
            Definition definition, AuditRequestContext context) {
        if (actor == null || "api_token".equals(actor.oauthProvider())) throw new DomainForbiddenException("error.forbidden");
        authorize(skillId, versionId, actor, memberships, true);
        validateDefinition(definition);
        UUID id = UUID.randomUUID();
        evals.insertSuite(id, versionId, definition, actor.userId());
        record(actor, versionId, "CREATE_SKILL_EVAL_SUITE", id, context);
        return overview(versionId);
    }

    @Transactional
    public Overview submit(long skillId, long versionId, PlatformPrincipal actor, Map<Long, NamespaceRole> memberships,
            ImportReport report, AuditRequestContext context) {
        authorize(skillId, versionId, actor, memberships, true);
        Suite suite = evals.latest(versionId);
        validateReport(suite, report);
        if (!evals.insertReport(report, actor.userId())) throw invalid();
        record(actor, versionId, "IMPORT_SKILL_EVAL_REPORT", report.reportId(), context);
        return overview(versionId);
    }

    private Overview overview(long versionId) {
        Suite suite = evals.latest(versionId);
        return new Overview(suite, suite == null ? List.of() : evals.reports(suite.id()), evals.runs(versionId));
    }

    private void authorize(long skillId, long versionId, PlatformPrincipal actor,
                           Map<Long, NamespaceRole> memberships, boolean write) {
        if (actor == null) throw new DomainForbiddenException("error.forbidden");
        boolean token = "api_token".equals(actor.oauthProvider());
        Set<String> roles = actor.platformRoles() == null ? Set.of() : actor.platformRoles();
        boolean platformAdministrator = hasPlatformEvalAccess(roles);
        boolean tokenCanEvaluate = platformAdministrator
                && (actor.tokenCapabilities().contains("skill:read")
                || actor.tokenCapabilities().contains("skill:manage"));
        if (token && !actor.tokenCapabilities().contains("skill:manage") && !tokenCanEvaluate) {
            throw new DomainForbiddenException("error.forbidden");
        }
        Skill skill = skills.findById(skillId).orElseThrow(() -> new DomainNotFoundException("error.skill.notFound", skillId));
        if (token && !platformAdministrator
                && (skill.getOwnerId() == null || !skill.getOwnerId().equals(actor.userId()))) {
            throw new DomainForbiddenException("error.forbidden");
        }
        if (token && !platformAdministrator) ownerAccess.assertCanWrite(skill, actor.userId(), Set.of());
        NamespaceRole role = memberships == null ? null : memberships.get(skill.getNamespaceId());
        if (!(ownerAccess.isResponsible(skill, actor.userId()) || role == NamespaceRole.OWNER || role == NamespaceRole.ADMIN
                || platformAdministrator)) {
            throw new DomainForbiddenException("error.forbidden");
        }
        if (write && !platformAdministrator) ownerAccess.assertCanWrite(skill, actor.userId(), roles);
        // Serialize definition/report writes for the same version and reject mismatched coordinates.
        var version = write ? versions.findByIdForUpdate(versionId) : versions.findById(versionId);
        version.filter(v -> v.getSkillId().equals(skillId))
                .orElseThrow(() -> new DomainNotFoundException("error.skill.version.notFound", versionId));
    }

    private boolean hasPlatformEvalAccess(Set<String> roles) {
        return roles.contains("SUPER_ADMIN") || roles.contains("SKILL_ADMIN") || roles.contains("USER_ADMIN");
    }

    static void validateDefinition(Definition definition) {
        if (definition == null || definition.cases() == null || definition.cases().isEmpty()
                || definition.cases().size() > 50) throw invalid();
        Set<String> ids = new HashSet<>();
        for (Case item : definition.cases()) {
            if (item == null || !identifier(item.id()) || !ids.add(item.id())
                    || !text(item.prompt(), 4000) || !criteria(item.acceptance()) || !criteria(item.forbidden())) throw invalid();
        }
    }

    static void validateReport(Suite suite, ImportReport report) {
        if (suite == null || report == null || report.reportId() == null || !suite.id().equals(report.suiteId())
                || !identifier(report.agent()) || !identifier(report.model()) || !identifier(report.engine())
                || report.cases() == null || report.cases().size() != suite.definition().cases().size()) throw invalid();
        Set<String> ids = new HashSet<>();
        suite.definition().cases().forEach(item -> ids.add(item.id()));
        for (CaseResult item : report.cases()) {
            if (item == null || !ids.remove(item.caseId()) || item.repeats() == null || item.baselinePassed() == null || item.skillPassed() == null || item.repeats() < 1 || item.repeats() > 20
                    || item.baselinePassed() < 0 || item.baselinePassed() > item.repeats()
                    || item.skillPassed() < 0 || item.skillPassed() > item.repeats()) throw invalid();
        }
        if (!ids.isEmpty()) throw invalid();
    }

    private static boolean identifier(String value) {
        return value != null && value.matches("[A-Za-z0-9][A-Za-z0-9._:/+-]{0,127}");
    }

    private static boolean text(String value, int max) {
        return value != null && !value.isBlank() && value.length() <= max;
    }

    private static boolean criteria(List<String> values) {
        return values != null && !values.isEmpty() && values.size() <= 12
                && values.stream().allMatch(value -> text(value, 500));
    }

    private static DomainBadRequestException invalid() {
        return new DomainBadRequestException("error.skill.eval.invalid");
    }

    private void record(PlatformPrincipal actor, long versionId, String action, UUID id, AuditRequestContext context) {
        audit.record(actor.userId(), action, "SKILL_VERSION", versionId, null, context.clientIp(),
                context.userAgent(), AuditDetail.of("evalId", id.toString()));
    }
}
