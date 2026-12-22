package com.iflytek.skillhub.controller;

import com.iflytek.skillhub.auth.rbac.PlatformPrincipal;
import com.iflytek.skillhub.auth.token.DefaultPersonalTokenProvisioner;
import com.iflytek.skillhub.dto.ApiResponse;
import com.iflytek.skillhub.dto.ApiResponseFactory;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/tokens")
public class DefaultPersonalTokenController extends BaseApiController {
    private final DefaultPersonalTokenProvisioner provisioner;

    public DefaultPersonalTokenController(ApiResponseFactory responses, DefaultPersonalTokenProvisioner provisioner) {
        super(responses);
        this.provisioner = provisioner;
    }

    @PostMapping("/default")
    public ApiResponse<Map<String, Boolean>> ensure(@AuthenticationPrincipal PlatformPrincipal principal) {
        if (principal == null || principal.tokenCapabilities() != null) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "A signed-in browser session is required");
        }
        return ok("response.success.read", Map.of("created", provisioner.ensureForUser(principal.userId())));
    }
}
