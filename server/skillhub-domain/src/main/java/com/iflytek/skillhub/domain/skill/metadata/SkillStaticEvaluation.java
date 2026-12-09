package com.iflytek.skillhub.domain.skill.metadata;

import com.iflytek.skillhub.domain.skill.validation.PackageEntry;
import java.util.List;
import java.util.regex.Pattern;

/** Documentation signals for human review, calculated without running the package. */
public record SkillStaticEvaluation(String rubric, List<Dimension> dimensions) {
    private static final Pattern HEADING = Pattern.compile("(?m)^#{1,6}\\s+\\S");
    private static final Pattern STEP = Pattern.compile("(?m)^\\s*\\d+[.)、]\\s*\\S");
    private static final Pattern EXAMPLE = Pattern.compile("example|示例|范例|예시|пример", Pattern.CASE_INSENSITIVE);
    private static final Pattern FAILURE = Pattern.compile("error|failure|troubleshoot|失败|异常|排错|오류|ошиб", Pattern.CASE_INSENSITIVE);
    private static final Pattern BOUNDARY = Pattern.compile("limitation|out of scope|when not|限制|不适用|제한|огранич", Pattern.CASE_INSENSITIVE);
    private static final Pattern CONFIRMATION = Pattern.compile("permission|confirmation|权限|确认|권한|подтверж", Pattern.CASE_INSENSITIVE);
    private static final Pattern INPUT = Pattern.compile("input|prerequisite|输入|前置|입력|входн", Pattern.CASE_INSENSITIVE);
    private static final Pattern OUTPUT = Pattern.compile("output|expected result|输出|预期结果|출력|результат", Pattern.CASE_INSENSITIVE);

    public static SkillStaticEvaluation assess(SkillMetadata metadata, List<PackageEntry> entries) {
        String body = metadata.body() == null ? "" : metadata.body();
        return new SkillStaticEvaluation("trace-static-v1", List.of(
                new Dimension("trust", List.of(
                        check("boundaries", BOUNDARY, body), check("confirmation", CONFIRMATION, body))),
                new Dimension("reliability", List.of(
                        check("steps", STEP, body), check("failure", FAILURE, body))),
                new Dimension("adaptability", List.of(
                        check("inputs", INPUT, body), check("examples", EXAMPLE, body))),
                new Dimension("convention", List.of(
                        new Check("skillMd", entries.stream().anyMatch(entry -> "SKILL.md".equals(entry.path()))),
                        check("headings", HEADING, body))),
                new Dimension("effectiveness", List.of(
                        new Check("description", metadata.description() != null && !metadata.description().isBlank()),
                        check("outputs", OUTPUT, body)))));
    }

    private static Check check(String id, Pattern pattern, String body) {
        return new Check(id, pattern.matcher(body).find());
    }

    public record Dimension(String id, List<Check> checks) {}
    public record Check(String id, boolean present) {}
}
