package com.iflytek.skillhub.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.iflytek.skillhub.auth.rbac.PlatformPrincipal;
import com.iflytek.skillhub.auth.token.ApiTokenScopeService;
import com.iflytek.skillhub.auth.token.ApiTokenService;
import com.iflytek.skillhub.dto.ApiResponseFactory;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class TokenRevealAccessTest {
    private final ApiTokenService tokens = mock(ApiTokenService.class);
    private final TokenController controller = new TokenController(tokens, mock(ApiResponseFactory.class),
            new ObjectMapper(), mock(ApiTokenScopeService.class));

    @Test
    void bearerCredentialCannotListRawSecretsEvenWhenItHasTokenManagementScope() {
        var bearer = new PlatformPrincipal("owner", "", "", "", "api_token", Set.of(), Set.of("token:manage"));
        var blocked = assertThrows(ResponseStatusException.class, () -> controller.reveal(bearer, 4L));
        assertEquals(HttpStatus.FORBIDDEN, blocked.getStatusCode());
        verifyNoInteractions(tokens);
    }

    @Test
    void browserLookupUsesTheCurrentOwnerAndReturnsNoStore() {
        var session = new PlatformPrincipal("owner", "", "", "", "local", Set.of());
        when(tokens.revealOwnToken(4L, "owner")).thenReturn("fixture-only");
        var response = controller.reveal(session, 4L);
        assertEquals("no-store", response.getHeaders().getFirst(HttpHeaders.CACHE_CONTROL));
        verify(tokens).revealOwnToken(4L, "owner");
    }
}
