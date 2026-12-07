package com.iflytek.skillhub.domain.event;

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
        Instant occurredAt) {
}
