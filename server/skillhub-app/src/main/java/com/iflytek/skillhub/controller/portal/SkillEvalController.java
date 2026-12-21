package com.iflytek.skillhub.controller.portal;

import com.iflytek.skillhub.auth.rbac.PlatformPrincipal;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.iflytek.skillhub.config.SkillEvalHookProperties;
import com.iflytek.skillhub.domain.shared.exception.DomainForbiddenException;
import com.iflytek.skillhub.domain.shared.exception.DomainBadRequestException;
import com.iflytek.skillhub.controller.BaseApiController;
import com.iflytek.skillhub.domain.namespace.NamespaceRole;
import com.iflytek.skillhub.dto.ApiResponse;
import com.iflytek.skillhub.dto.ApiResponseFactory;
import com.iflytek.skillhub.dto.SkillEvalDtos.*;
import com.iflytek.skillhub.service.AuditRequestContext;
import com.iflytek.skillhub.service.SkillEvalAppService;
import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.util.Map;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.UUID;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/skill-evals/{skillId}/{versionId}")
public class SkillEvalController extends BaseApiController {
    private final SkillEvalAppService service;
    private final SkillEvalHookProperties hookProperties;
    private final ObjectMapper mapper;

    public SkillEvalController(ApiResponseFactory factory, SkillEvalAppService service,
                               SkillEvalHookProperties hookProperties, ObjectMapper mapper) {
        super(factory);
        this.service = service;
        this.hookProperties = hookProperties;
        this.mapper = mapper;
    }

    @GetMapping
    public ApiResponse<Overview> get(@PathVariable long skillId, @PathVariable long versionId,
            @AuthenticationPrincipal PlatformPrincipal actor,
            @RequestAttribute(value = "userNsRoles", required = false) Map<Long, NamespaceRole> roles) {
        return ok("skill.eval.loaded", service.get(skillId, versionId, actor, roles));
    }

    @PostMapping("/definition")
    public ApiResponse<Overview> define(@PathVariable long skillId, @PathVariable long versionId,
            @AuthenticationPrincipal PlatformPrincipal actor,
            @RequestAttribute(value = "userNsRoles", required = false) Map<Long, NamespaceRole> roles,
            @RequestBody Definition definition, HttpServletRequest request) {
        return ok("skill.eval.saved", service.define(skillId, versionId, actor, roles, definition, AuditRequestContext.from(request)));
    }

    @PostMapping("/reports")
    public ApiResponse<Overview> submit(@PathVariable long skillId, @PathVariable long versionId,
            @AuthenticationPrincipal PlatformPrincipal actor,
            @RequestAttribute(value = "userNsRoles", required = false) Map<Long, NamespaceRole> roles,
            @RequestBody ImportReport report, HttpServletRequest request) {
        return ok("skill.eval.saved", service.submit(skillId, versionId, actor, roles, report, AuditRequestContext.from(request)));
    }

    @io.swagger.v3.oas.annotations.Hidden
    @GetMapping("/runs/{eventId}/input")
    public ResponseEntity<byte[]> input(@PathVariable long skillId, @PathVariable long versionId,
            @PathVariable UUID eventId, @RequestHeader("X-SkillHub-Signature") String signature) {
        String signedInput = "GET /api/v1/skill-evals/" + skillId + "/" + versionId + "/runs/" + eventId + "/input";
        verifySignature(signature, signedInput.getBytes(StandardCharsets.UTF_8));
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .contentType(new MediaType("text", "plain", StandardCharsets.UTF_8))
                .body(service.readRunInput(skillId, versionId, eventId));
    }

    @PutMapping("/runs/{eventId}")
    @io.swagger.v3.oas.annotations.parameters.RequestBody(
            required = true,
            content = @io.swagger.v3.oas.annotations.media.Content(
                    mediaType = "application/json",
                    schema = @io.swagger.v3.oas.annotations.media.Schema(implementation = RunUpdate.class)))
    public ApiResponse<Void> updateRun(@PathVariable long skillId, @PathVariable long versionId,
            @PathVariable UUID eventId,
            @RequestHeader(value = "X-SkillHub-Signature", required = false) String signature,
            @AuthenticationPrincipal PlatformPrincipal actor,
            @RequestAttribute(value = "userNsRoles", required = false) Map<Long, NamespaceRole> roles,
            HttpServletRequest request) {
        byte[] body;
        try { body = request.getInputStream().readNBytes(220_001); }
        catch (IOException exception) { throw new DomainBadRequestException("error.skill.eval.invalid"); }
        if (body.length > 220_000) throw new DomainBadRequestException("error.skill.eval.invalid");
        if (signature != null) verifySignature(signature, body);
        else service.authorizeRunUpdate(skillId, versionId, actor, roles);
        RunUpdate update;
        try { update = mapper.readValue(body, RunUpdate.class); }
        catch (Exception exception) { throw new DomainBadRequestException("error.skill.eval.invalid"); }
        service.updateRun(skillId, versionId, eventId, update);
        return ok("skill.eval.saved", null);
    }

    private void verifySignature(String signature, byte[] body) {
        if (!hookProperties.isEnabled() || signature == null || !signature.startsWith("sha256=")) {
            throw new DomainForbiddenException("error.forbidden");
        }
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(hookProperties.getSigningSecret().getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            String expected = "sha256=" + HexFormat.of().formatHex(mac.doFinal(body));
            if (!MessageDigest.isEqual(expected.getBytes(StandardCharsets.US_ASCII), signature.getBytes(StandardCharsets.US_ASCII))) {
                throw new DomainForbiddenException("error.forbidden");
            }
        } catch (DomainForbiddenException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new DomainForbiddenException("error.forbidden");
        }
    }
}
