package com.iflytek.skillhub.controller.portal;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.iflytek.skillhub.auth.rbac.PlatformPrincipal;
import com.iflytek.skillhub.controller.BaseApiController;
import com.iflytek.skillhub.domain.skill.service.SkillDownloadService;
import com.iflytek.skillhub.dto.ApiResponse;
import com.iflytek.skillhub.dto.ApiResponseFactory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Copies explicitly selected public versions to an operator-approved Multica workspace. */
@RestController
@RequestMapping("/api/web")
public class MulticaSkillImportController extends BaseApiController {
    static final int MAX_ARCHIVE_BYTES = 15 * 1024 * 1024;
    private static final Logger log = LoggerFactory.getLogger(MulticaSkillImportController.class);
    private final SkillDownloadService downloads;
    private final String executable;
    private final String profile;
    private final List<Workspace> workspaces;

    public MulticaSkillImportController(
            ApiResponseFactory responses,
            SkillDownloadService downloads,
            ObjectMapper json,
            @Value("${SKILLHUB_MULTICA_CLI:}") String executable,
            @Value("${SKILLHUB_MULTICA_PROFILE:skillhub-import}") String profile,
            @Value("${SKILLHUB_MULTICA_WORKSPACES:[]}") String targets) throws IOException {
        super(responses);
        this.downloads = downloads;
        this.executable = executable.trim();
        this.profile = profile.trim();
        if (this.executable.isEmpty()) {
            workspaces = List.of();
            return;
        }
        if (!Path.of(this.executable).isAbsolute() || !this.profile.matches("[A-Za-z0-9_-]+")) {
            throw new IllegalArgumentException("Use an absolute Multica CLI path and a named profile");
        }
        workspaces = List.copyOf(json.readValue(targets, new TypeReference<List<Workspace>>() {}));
        Set<UUID> unique = new java.util.HashSet<>();
        for (Workspace workspace : workspaces) {
            if (workspace.id() == null || workspace.name() == null || workspace.name().isBlank()
                    || !unique.add(workspace.id())) {
                throw new IllegalArgumentException("Multica workspace entries must have unique IDs and names");
            }
        }
    }

    @GetMapping("/multica-import/workspaces")
    public ApiResponse<List<Workspace>> list(@AuthenticationPrincipal PlatformPrincipal principal) {
        requireAdmin(principal);
        return ok("response.success.read", workspaces);
    }

    @PostMapping("/skills/{namespace}/{slug}/versions/{version}/multica-import")
    public ApiResponse<ImportResult> copy(
            @PathVariable String namespace, @PathVariable String slug, @PathVariable String version,
            @RequestParam(required = false) Long skillId,
            @RequestBody ImportRequest request,
            @AuthenticationPrincipal PlatformPrincipal principal) throws IOException {
        requireAdmin(principal);
        if (executable.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Multica import is not configured");
        }
        Workspace target = workspaces.stream().filter(w -> w.id().equals(request.workspaceId())).findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Select a configured workspace"));
        // Resolve with the existing anonymous policy, not the caller's admin visibility:
        // only a public, downloadable published version can leave SkillHub through this route.
        var download = downloads.downloadVersion(namespace, slug, version, skillId, null, Map.of(), Set.of());
        if (download.contentLength() > MAX_ARCHIVE_BYTES) {
            throw new ResponseStatusException(HttpStatus.PAYLOAD_TOO_LARGE, "Skill archive exceeds 15 MiB");
        }
        Path archive = Files.createTempFile("skillhub-multica-", ".zip");
        try {
            byte[] bytes;
            try (var in = download.openContent()) {
                bytes = in.readNBytes(MAX_ARCHIVE_BYTES + 1);
            }
            if (bytes.length > MAX_ARCHIVE_BYTES) {
                throw new ResponseStatusException(HttpStatus.PAYLOAD_TOO_LARGE, "Skill archive exceeds 15 MiB");
            }
            Files.write(archive, bytes);
            runImport(target.id(), archive);
            log.info("Multica skill copy: {}/{}@{}, workspace={}", namespace, slug, version, target.id());
            return ok("response.success.read", new ImportResult(target.name(), version));
        } finally {
            try {
                Files.deleteIfExists(archive);
            } catch (IOException e) {
                log.warn("Could not remove temporary Multica import archive");
            }
        }
    }

    void runImport(UUID workspaceId, Path archive) {
        Process process = null;
        try {
            // No shell, raw CLI output, user-supplied flags, or credentials in the arguments.
            process = new ProcessBuilder(command(workspaceId, archive))
                    .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                    .redirectError(ProcessBuilder.Redirect.DISCARD)
                    .start();
            process.getOutputStream().close();
            if (!process.waitFor(25, TimeUnit.SECONDS)) {
                throw new ResponseStatusException(HttpStatus.GATEWAY_TIMEOUT,
                        "Import not confirmed. Check the Multica workspace before retrying.");
            }
            if (process.exitValue() != 0) {
                throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,
                        "Multica CLI did not confirm import. Check configuration, permissions or a naming conflict.");
            }
        } catch (IOException e) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Could not run Multica CLI");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Multica import interrupted");
        } finally {
            if (process != null && process.isAlive()) process.destroyForcibly();
        }
    }

    List<String> command(UUID workspaceId, Path archive) {
        return List.of(executable, "skill", "import", "--profile", profile,
                "--workspace-id", workspaceId.toString(), "--file", archive.toString(),
                "--on-conflict", "fail");
    }

    private static void requireAdmin(PlatformPrincipal principal) {
        if (principal == null || principal.platformRoles() == null
                || !principal.platformRoles().contains("SUPER_ADMIN")) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Multica import requires a site administrator");
        }
    }

    public record Workspace(UUID id, String name) {}
    public record ImportRequest(UUID workspaceId) {}
    public record ImportResult(String workspaceName, String version) {}
}
