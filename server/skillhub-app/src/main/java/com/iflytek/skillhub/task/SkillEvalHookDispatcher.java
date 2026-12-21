package com.iflytek.skillhub.task;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.iflytek.skillhub.config.SkillEvalHookProperties;
import com.iflytek.skillhub.repository.SkillEvalRepository;
import com.iflytek.skillhub.repository.SkillEvalRepository.HookRun;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class SkillEvalHookDispatcher {
    private static final Logger log = LoggerFactory.getLogger(SkillEvalHookDispatcher.class);
    private final SkillEvalRepository evaluations;
    private final SkillEvalHookProperties properties;
    private final ObjectMapper mapper;
    private final HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3))
            .followRedirects(HttpClient.Redirect.NEVER).build();
    private final Clock clock = Clock.systemUTC();

    public SkillEvalHookDispatcher(SkillEvalRepository evaluations, SkillEvalHookProperties properties,
                                   ObjectMapper mapper) {
        this.evaluations = evaluations;
        this.properties = properties;
        this.mapper = mapper;
    }

    @Scheduled(fixedDelayString = "${skillhub.skill-eval.hook.dispatch-interval-ms:5000}")
    public void dispatch() {
        if (!properties.isEnabled()) return;
        properties.validate();
        Instant now = Instant.now(clock);
        List<HookRun> runs = evaluations.claimHooks(now, 10);
        for (HookRun run : runs) send(run);
    }

    private void send(HookRun run) {
        try {
            String body = mapper.writeValueAsString(payload(run));
            String signature = "sha256=" + HexFormat.of().formatHex(hmac(body));
            HttpRequest request = HttpRequest.newBuilder(URI.create(properties.getEndpoint()))
                    .timeout(Duration.ofSeconds(8)).header("Content-Type", "application/json")
                    .header("X-SkillHub-Signature", signature)
                    .header("X-SkillHub-Event-Id", run.eventId().toString())
                    .header("Idempotency-Key", run.eventId().toString())
                    .POST(HttpRequest.BodyPublishers.ofString(body)).build();
            HttpResponse<Void> response = client.send(request, HttpResponse.BodyHandlers.discarding());
            if (response.statusCode() >= 200 && response.statusCode() < 300) {
                evaluations.hookDelivered(run.eventId(), Instant.now(clock));
            } else {
                retry(run, "HTTP_" + response.statusCode());
            }
        } catch (Exception exception) {
            if (exception instanceof InterruptedException) Thread.currentThread().interrupt();
            retry(run, exception.getClass().getSimpleName());
        }
    }

    private Map<String, Object> payload(HookRun run) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("eventId", run.eventId());
        body.put("event", "skill.evaluation.requested");
        body.put("skillId", run.skillId());
        body.put("versionId", run.versionId());
        body.put("namespaceId", run.namespaceId());
        body.put("namespace", run.namespaceSlug());
        body.put("skill", run.skillSlug());
        body.put("version", run.version());
        body.put("versionStatus", run.versionStatus());
        body.put("manifestSha256", run.manifestSha256());
        body.put("submittedBy", run.submittedBy());
        body.put("staticReview", run.staticReview());
        String resultEndpoint = properties.getResultEndpoint()
                .replace("{skillId}", run.skillId().toString())
                .replace("{versionId}", run.versionId().toString())
                .replace("{eventId}", run.eventId().toString());
        body.put("resultEndpoint", resultEndpoint);
        body.put("inputEndpoint", resultEndpoint + "/input");
        body.put("occurredAt", run.createdAt());
        return body;
    }

    private void retry(HookRun run, String code) {
        long delay = Math.min(3600, 1L << Math.min(run.attempts(), 11));
        evaluations.hookRetry(run.eventId(), Instant.now(clock).plusSeconds(delay), code);
        log.warn("Skill Eval hook delivery failed eventId={}, errorCode={}", run.eventId(), code);
    }

    private byte[] hmac(String body) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(properties.getSigningSecret().getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        return mac.doFinal(body.getBytes(StandardCharsets.UTF_8));
    }
}
