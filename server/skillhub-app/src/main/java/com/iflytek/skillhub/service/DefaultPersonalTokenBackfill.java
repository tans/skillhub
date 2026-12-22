package com.iflytek.skillhub.service;

import com.iflytek.skillhub.auth.token.ApiTokenService;
import com.iflytek.skillhub.auth.token.DefaultPersonalTokenProvisioner;
import com.iflytek.skillhub.domain.user.UserAccountRepository;
import com.iflytek.skillhub.domain.user.UserStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Component;

/** Explicit operator switch for bulk issuance to already-active accounts. */
@Component
public class DefaultPersonalTokenBackfill implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(DefaultPersonalTokenBackfill.class);
    private final UserAccountRepository users;
    private final ApiTokenService tokens;
    private final DefaultPersonalTokenProvisioner provisioner;
    private final boolean enabled;

    public DefaultPersonalTokenBackfill(UserAccountRepository users, ApiTokenService tokens,
                                        DefaultPersonalTokenProvisioner provisioner,
                                        @Value("${SKILLHUB_TOKEN_BACKFILL_EXISTING_USERS:false}") boolean enabled) {
        this.users = users;
        this.tokens = tokens;
        this.provisioner = provisioner;
        this.enabled = enabled;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!enabled || !tokens.recoveryEnabled()) return;
        int page = 0;
        int created = 0;
        int errors = 0;
        boolean more;
        do {
            var batch = users.search("", UserStatus.ACTIVE, PageRequest.of(page++, 100, Sort.by("id")));
            for (var user : batch) {
                try {
                    if (provisioner.ensureForUser(user.getId())) created++;
                } catch (RuntimeException e) {
                    errors++;
                }
            }
            more = batch.hasNext();
        } while (more);
        log.info("Default personal token backfill completed: created={}, failed={}", created, errors);
    }
}
