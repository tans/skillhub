package com.iflytek.skillhub.config;

import jakarta.annotation.PostConstruct;
import java.net.URI;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Component
@ConfigurationProperties(prefix = "skillhub.skill-eval.hook")
public class SkillEvalHookProperties {
    private boolean enabled;
    private String endpoint = "";
    private String resultEndpoint = "";
    private String signingSecret = "";

    @PostConstruct
    public void validateOnStartup() { validate(); }

    public void validate() {
        if (!enabled) return;
        validateUrl(endpoint);
        if (resultEndpoint == null || !resultEndpoint.contains("{skillId}")
                || !resultEndpoint.contains("{versionId}") || !resultEndpoint.contains("{eventId}")
                || resultEndpoint.indexOf("{skillId}") != resultEndpoint.lastIndexOf("{skillId}")
                || resultEndpoint.indexOf("{versionId}") != resultEndpoint.lastIndexOf("{versionId}")
                || resultEndpoint.indexOf("{eventId}") != resultEndpoint.lastIndexOf("{eventId}")) {
            throw new IllegalStateException("skillhub.skill-eval.hook.result-endpoint must contain {skillId}, {versionId} and {eventId}");
        }
        validateUrl(resultEndpoint.replace("{skillId}", "1").replace("{versionId}", "1")
                .replace("{eventId}", "event-id"));
        if (signingSecret == null || signingSecret.length() < 32) {
            throw new IllegalStateException("skillhub.skill-eval.hook.signing-secret must contain at least 32 characters");
        }
    }

    private void validateUrl(String value) {
        try {
            URI uri = URI.create(value);
            String host = uri.getHost();
            if (!("http".equals(uri.getScheme()) || "https".equals(uri.getScheme()))
                    || host == null || uri.getUserInfo() != null || uri.getQuery() != null
                    || uri.getFragment() != null || host.equals("0.0.0.0")
                    || host.startsWith("169.254.") || host.equals("100.100.100.200")
                    || host.equalsIgnoreCase("metadata")
                    || host.equalsIgnoreCase("metadata.google.internal")) {
                throw new IllegalArgumentException();
            }
        } catch (RuntimeException exception) {
            throw new IllegalStateException("skillhub.skill-eval.hook URL must be an explicit HTTP(S) URL");
        }
    }

    public boolean isEnabled() { return enabled; }
    public void setEnabled(boolean enabled) { this.enabled = enabled; }
    public String getEndpoint() { return endpoint; }
    public void setEndpoint(String endpoint) { this.endpoint = endpoint; }
    public String getResultEndpoint() { return resultEndpoint; }
    public void setResultEndpoint(String resultEndpoint) { this.resultEndpoint = resultEndpoint; }
    public String getSigningSecret() { return signingSecret; }
    public void setSigningSecret(String signingSecret) { this.signingSecret = signingSecret; }
}
