package com.iflytek.skillhub.auth.oneauth;

import com.iflytek.skillhub.auth.oauth.OAuthClaims;
import com.iflytek.skillhub.auth.oauth.OAuthLoginFlowService;
import com.iflytek.skillhub.auth.oauth.OAuthLoginRedirectSupport;
import com.iflytek.skillhub.auth.session.PlatformSessionService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.security.core.AuthenticationException;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@Controller
@ConditionalOnProperty(name = "skillhub.oneauth.enabled", havingValue = "true")
public class OneAuthLoginController {
    public static final String PROVIDER = "oneauth";
    public static final String START_PATH = "/oauth2/authorization/oneauth/start";
    private static final String CALLBACK_PATH = "/login/oauth2/oneauth";
    private static final Pattern STATE = Pattern.compile("[A-Za-z0-9_-]{43}");
    private static final SecureRandom RANDOM = new SecureRandom();

    private final StringRedisTemplate redis;
    private final OAuthLoginFlowService loginFlow;
    private final PlatformSessionService sessions;
    private final OneAuthAssertionVerifier verifier;
    private final Set<String> origins;

    OneAuthLoginController(StringRedisTemplate redis, OAuthLoginFlowService loginFlow,
                           PlatformSessionService sessions, OneAuthAssertionVerifier verifier,
                           @Value("${skillhub.oneauth.origins}") Set<String> origins) {
        this.redis = redis;
        this.loginFlow = loginFlow;
        this.sessions = sessions;
        this.verifier = verifier;
        this.origins = Set.copyOf(origins);
    }

    @GetMapping(START_PATH)
    public void start(HttpServletRequest request, HttpServletResponse response) throws IOException {
        protectResponse(response);
        byte[] nonce = new byte[32];
        RANDOM.nextBytes(nonce);
        String state = Base64.getUrlEncoder().withoutPadding().encodeToString(nonce);
        String callback = callback(request, state);
        if (callback == null) {
            response.setStatus(HttpServletResponse.SC_BAD_REQUEST);
            return;
        }

        String returnTo = OAuthLoginRedirectSupport.sanitizeReturnTo(request.getParameter("returnTo"));
        if (returnTo == null || returnTo.length() > 2048) {
            returnTo = OAuthLoginRedirectSupport.DEFAULT_TARGET_URL;
        }
        redis.opsForValue().set(transactionKey(request.getSession().getId(), callback),
                returnTo, Duration.ofMinutes(10));
        response.sendRedirect(OneAuthAssertionVerifier.ISSUER + "/login?return_to="
                + URLEncoder.encode(callback, StandardCharsets.UTF_8));
    }

    @GetMapping(CALLBACK_PATH)
    public void complete(HttpServletRequest request, HttpServletResponse response) throws IOException {
        protectResponse(response);
        String state = singleParameter(request, "state");
        String token = singleParameter(request, "token");
        var session = request.getSession(false);
        String callback = STATE.matcher(state).matches() ? callback(request, state) : null;
        if (session == null || callback == null || token.isEmpty()) {
            redirectToLogin(request, response);
            return;
        }

        String returnTo = redis.opsForValue().getAndDelete(transactionKey(session.getId(), callback));
        if (returnTo == null) {
            redirectToLogin(request, response);
            return;
        }

        String email;
        try {
            email = verifier.verify(token, callback, Instant.now());
        } catch (IllegalArgumentException e) {
            redirectToLogin(request, response);
            return;
        }

        String destination = returnTo;
        try {
            String displayName = email.substring(0, Math.min(128, email.indexOf('@')));
            var principal = loginFlow.authenticate(new OAuthClaims(
                    PROVIDER, email, email, true, displayName, Map.of()));
            sessions.establishSession(principal, request);
        } catch (AuthenticationException e) {
            destination = loginFlow.resolveFailureRedirect(e, returnTo);
            if (destination == null) {
                destination = "/login";
            }
        }
        response.sendRedirect(request.getContextPath() + destination);
    }

    private String callback(HttpServletRequest request, String state) {
        URI base = ServletUriComponentsBuilder.fromContextPath(request).build().toUri();
        String origin = base.getScheme() + "://" + base.getRawAuthority();
        if (!"https".equals(base.getScheme()) || !origins.contains(origin)) {
            return null;
        }
        return base + CALLBACK_PATH + "?state=" + state;
    }

    private static String transactionKey(String sessionId, String callback) {
        return "skillhub:oneauth:" + sessionId + ":" + callback;
    }

    private static String singleParameter(HttpServletRequest request, String name) {
        String[] values = request.getParameterValues(name);
        return values != null && values.length == 1 ? values[0] : "";
    }

    private static void protectResponse(HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-store");
        response.setHeader("Referrer-Policy", "no-referrer");
    }

    private static void redirectToLogin(HttpServletRequest request, HttpServletResponse response) throws IOException {
        response.sendRedirect(request.getContextPath() + "/login");
    }
}
