package com.iflytek.skillhub.controller.portal;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.iflytek.skillhub.auth.rbac.PlatformPrincipal;
import com.iflytek.skillhub.domain.skill.service.SkillDownloadService;
import com.iflytek.skillhub.dto.ApiResponseFactory;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.io.ByteArrayInputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class MulticaSkillImportControllerTest {
    static final UUID TARGET = UUID.fromString("10000000-0000-4000-8000-000000000001");
    static final UUID OTHER = UUID.fromString("10000000-0000-4000-8000-000000000002");
    @TempDir Path dir;
    private final SkillDownloadService downloads = mock(SkillDownloadService.class);

    private MulticaSkillImportController controller(String cli) throws Exception {
        String json = "[{\"id\":\"" + TARGET + "\",\"name\":\"JAI\"},"
                + "{\"id\":\"" + OTHER + "\",\"name\":\"Sandbox\"}]";
        return new MulticaSkillImportController(mock(ApiResponseFactory.class), downloads,
                new ObjectMapper(), cli, "skillhub-import", json);
    }

    private PlatformPrincipal admin() {
        PlatformPrincipal principal = mock(PlatformPrincipal.class);
        when(principal.platformRoles()).thenReturn(Set.of("SUPER_ADMIN"));
        return principal;
    }

    @Test
    void deniesOrdinaryCallerAndUnknownWorkspaceBeforeFetching() throws Exception {
        var endpoint = controller(dir.resolve("multica").toString());
        var request = new MulticaSkillImportController.ImportRequest(TARGET);
        var denied = assertThrows(ResponseStatusException.class,
                () -> endpoint.copy("global", "demo", "1.0.0", 7L, request, null));
        assertEquals(HttpStatus.FORBIDDEN, denied.getStatusCode());
        var badTarget = new MulticaSkillImportController.ImportRequest(UUID.randomUUID());
        var rejected = assertThrows(ResponseStatusException.class,
                () -> endpoint.copy("global", "demo", "1.0.0", 7L, badTarget, admin()));
        assertEquals(HttpStatus.BAD_REQUEST, rejected.getStatusCode());
        verifyNoInteractions(downloads);
    }

    @Test
    void disabledWithoutExplicitCliConfiguration() throws Exception {
        var endpoint = controller("");
        var request = new MulticaSkillImportController.ImportRequest(TARGET);
        var rejected = assertThrows(ResponseStatusException.class,
                () -> endpoint.copy("global", "demo", "1.0.0", 7L, request, admin()));
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, rejected.getStatusCode());
        verifyNoInteractions(downloads);
    }

    @Test
    @EnabledOnOs({OS.LINUX, OS.MAC})
    void transfersRequestedVersionWithChosenWorkspaceThroughCli() throws Exception {
        // Stand-in for the executable: no network, credentials, or uploaded package execution.
        Path cli = dir.resolve("mock-multica");
        Files.writeString(cli, """
                #!/bin/sh
                [ "$#" -eq 10 ] && [ "$1" = skill ] && [ "$2" = import ] &&
                [ "$3" = --profile ] && [ "$4" = skillhub-import ] &&
                [ "$5" = --workspace-id ] && [ "$6" = %s ] &&
                [ "$7" = --file ] && [ "$(cat "$8")" = sample-archive ] &&
                [ "$9" = --on-conflict ] && [ "${10}" = fail ]
                """.formatted(OTHER));
        assertTrue(cli.toFile().setExecutable(true));
        var endpoint = controller(cli.toString());
        byte[] payload = "sample-archive".getBytes(java.nio.charset.StandardCharsets.UTF_8);
        when(downloads.downloadVersion("global", "demo", "1.2.3", 7L, null, Map.of(), Set.of()))
                .thenReturn(new SkillDownloadService.DownloadResult(() -> new ByteArrayInputStream(payload),
                        "demo.zip", payload.length, "application/zip", null, false));
        assertDoesNotThrow(() -> endpoint.copy("global", "demo", "1.2.3", 7L,
                new MulticaSkillImportController.ImportRequest(OTHER), admin()));
        verify(downloads).downloadVersion("global", "demo", "1.2.3", 7L, null, Map.of(), Set.of());
    }
}
