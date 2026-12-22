package com.iflytek.skillhub.auth.token;

import com.iflytek.skillhub.auth.entity.ApiToken;
import com.iflytek.skillhub.auth.repository.ApiTokenRepository;
import com.iflytek.skillhub.domain.shared.exception.DomainNotFoundException;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class TokenSecretCipherTest {
    private static final String TOKEN = "synthetic-only";
    private final TokenSecretCipher cipher = new TokenSecretCipher(
            Base64.getEncoder().encodeToString(new byte[32]));

    @Test
    void roundTripsWithoutPersistingTheRawValueAndBindsTheOwner() {
        String record = cipher.seal(TOKEN, "owner", "fingerprint");
        assertFalse(record.contains(TOKEN));
        assertNotEquals(record, cipher.seal(TOKEN, "owner", "fingerprint"));
        assertEquals(TOKEN, cipher.open(record, "owner", "fingerprint"));
        assertThrows(IllegalStateException.class, () -> cipher.open(record, "other", "fingerprint"));
        assertThrows(IllegalStateException.class, () -> cipher.open(record, "owner", "other-token"));
    }

    @Test
    void credentialRecoveryRejectsOtherOwnersLegacyAndRevokedTokens() {
        var repo = mock(ApiTokenRepository.class);
        var clock = Clock.fixed(Instant.parse("2026-12-22T00:00:00Z"), ZoneOffset.UTC);
        var service = new ApiTokenService(repo, clock, mock(ApiTokenScopeService.class), cipher);
        var record = new ApiToken("owner", "demo", "sk_fake", "fingerprint", "[]");
        when(repo.findById(4L)).thenReturn(Optional.of(record));
        assertThrows(DomainNotFoundException.class, () -> service.revealOwnToken(4L, "owner"));
        record.setEncryptedSecret(cipher.seal(TOKEN, "owner", "fingerprint"));
        assertEquals(TOKEN, service.revealOwnToken(4L, "owner"));
        assertThrows(DomainNotFoundException.class, () -> service.revealOwnToken(4L, "not-owner"));
        service.revokeToken(4L, "owner");
        assertNull(record.getEncryptedSecret());
        assertThrows(DomainNotFoundException.class, () -> service.revealOwnToken(4L, "owner"));
    }
}
