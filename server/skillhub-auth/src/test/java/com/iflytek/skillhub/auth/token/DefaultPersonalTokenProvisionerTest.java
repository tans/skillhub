package com.iflytek.skillhub.auth.token;

import com.iflytek.skillhub.domain.user.UserAccount;
import com.iflytek.skillhub.domain.user.UserAccountRepository;
import com.iflytek.skillhub.domain.user.UserStatus;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class DefaultPersonalTokenProvisionerTest {
    private final UserAccountRepository users = mock(UserAccountRepository.class);
    private final ApiTokenService tokens = mock(ApiTokenService.class);
    private final PlatformTransactionManager tx = mock(PlatformTransactionManager.class);
    private final DefaultPersonalTokenProvisioner provisioner = new DefaultPersonalTokenProvisioner(users, tokens, tx);

    @Test
    void issuesOnceAndNeverReplacesAUserTokenWithTheSameName() {
        var user = new UserAccount("owner", "demo", null, null);
        user.setStatus(UserStatus.ACTIVE);
        when(users.findLockedFreshById("owner")).thenReturn(Optional.of(user));
        when(tx.getTransaction(any())).thenAnswer(invocation -> new SimpleTransactionStatus());
        when(tokens.recoveryEnabled()).thenReturn(true);
        when(tokens.isNameInUse("owner", "默认")).thenReturn(true);
        when(tokens.hasManagedDefault("owner")).thenReturn(false, true);
        assertTrue(provisioner.ensureForUser("owner"));
        assertFalse(provisioner.ensureForUser("owner"));
        verify(tokens).createManagedDefaultToken("owner", "默认 (2)", DefaultPersonalTokenProvisioner.SCOPES);
    }

    @Test
    void disabledWithoutTheRecoveryKey() {
        assertFalse(provisioner.ensureForUser("owner"));
        verifyNoInteractions(users, tx);
    }
}
