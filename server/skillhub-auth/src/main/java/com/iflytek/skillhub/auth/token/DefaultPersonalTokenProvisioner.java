package com.iflytek.skillhub.auth.token;

import com.iflytek.skillhub.domain.event.UserActivatedEvent;
import com.iflytek.skillhub.domain.user.UserAccountRepository;
import com.iflytek.skillhub.domain.user.UserStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class DefaultPersonalTokenProvisioner {
    private static final Logger log = LoggerFactory.getLogger(DefaultPersonalTokenProvisioner.class);
    // All standard self-service scopes. Actual access still requires the owner's current platform and namespace roles.
    static final String SCOPES = "[\"skill:read\",\"skill:submit\",\"skill:publish-private\","
            + "\"skill:manage\",\"skill:delete\",\"token:manage\",\"namespace:read\",\"namespace:manage\"]";
    private final UserAccountRepository users;
    private final ApiTokenService tokens;
    private final TransactionTemplate transaction;

    public DefaultPersonalTokenProvisioner(UserAccountRepository users, ApiTokenService tokens,
                                           PlatformTransactionManager transactionManager) {
        this.users = users;
        this.tokens = tokens;
        this.transaction = new TransactionTemplate(transactionManager);
        this.transaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    @TransactionalEventListener
    public void onUserActivated(UserActivatedEvent event) {
        try {
            ensureForUser(event.userId());
        } catch (RuntimeException e) {
            // The account is already committed. A token-list visit or backfill can retry.
            log.warn("Automatic personal token issuance did not complete ({})", e.getClass().getSimpleName());
        }
    }

    public boolean ensureForUser(String userId) {
        if (!tokens.recoveryEnabled()) return false;
        return Boolean.TRUE.equals(transaction.execute(status -> {
            var owner = users.findLockedFreshById(userId);
            if (owner.isEmpty() || owner.get().getStatus() != UserStatus.ACTIVE
                    || tokens.hasManagedDefault(userId)
                    || tokens.listActiveTokens(userId).stream().anyMatch(tokens::isRecoverable)) {
                return false;
            }
            // Never revoke a manually created credential to claim the display name.
            String name = "默认";
            for (int suffix = 2; tokens.isNameInUse(userId, name); suffix++) {
                name = "默认 (" + suffix + ")";
            }
            tokens.createManagedDefaultToken(userId, name, SCOPES);
            return true;
        }));
    }
}
