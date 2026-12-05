package com.iflytek.skillhub.controller.portal;

import com.iflytek.skillhub.auth.rbac.PlatformPrincipal;
import com.iflytek.skillhub.controller.BaseApiController;
import com.iflytek.skillhub.domain.namespace.NamespaceRole;
import com.iflytek.skillhub.dto.ApiResponse;
import com.iflytek.skillhub.dto.ApiResponseFactory;
import com.iflytek.skillhub.dto.SkillEvalDtos.*;
import com.iflytek.skillhub.service.AuditRequestContext;
import com.iflytek.skillhub.service.SkillEvalAppService;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Map;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/skill-evals/{skillId}/{versionId}")
public class SkillEvalController extends BaseApiController {
    private final SkillEvalAppService service;

    public SkillEvalController(ApiResponseFactory factory, SkillEvalAppService service) {
        super(factory);
        this.service = service;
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
}
