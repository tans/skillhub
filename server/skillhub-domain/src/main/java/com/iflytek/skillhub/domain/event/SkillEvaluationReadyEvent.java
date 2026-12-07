package com.iflytek.skillhub.domain.event;

public record SkillEvaluationReadyEvent(Long versionId, boolean safe, String reasonCode) {
}
