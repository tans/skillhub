package com.iflytek.skillhub.domain.event;

import com.iflytek.skillhub.domain.skill.metadata.SkillStaticEvaluation;
import java.time.Instant;
import java.util.UUID;

public record SkillEvaluationRequestedEvent(
        UUID eventId,
        Long skillId,
        Long versionId,
        Long namespaceId,
        String namespaceSlug,
        String skillSlug,
        String version,
        String submittedBy,
        String versionStatus,
        String manifestSha256,
        boolean ready,
        Instant occurredAt,
        SkillStaticEvaluation staticReview) {
}
