package com.finbooks.common.maintenance;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Every night, deletes login rows nobody can use any more, so the tables do not grow forever:
 *
 *   refresh_tokens            30 days after they expired. Not at once: a revoked token that
 *                             turns up again ends all that user's sessions (AuthService), and
 *                             that warning stays useful for a while after expiry.
 *   organization_invitations  30 days after they expired (open, accepted or cancelled alike;
 *                             the audit log keeps who was invited and who joined).
 *
 * Plain SQL with JdbcTemplate: one DELETE per table instead of loading rows as entities.
 * Running it twice, or on two servers at once, is harmless: the second run finds nothing.
 */
@Component
public class NightlyCleanup {

    static final Duration RETENTION = Duration.ofDays(30);

    private static final Logger log = LoggerFactory.getLogger(NightlyCleanup.class);

    private final JdbcTemplate jdbc;
    private final Clock clock;

    public NightlyCleanup(JdbcTemplate jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    /** 03:30 in India, when nobody is working. (cron: second minute hour day month weekday) */
    @Scheduled(cron = "0 30 3 * * *", zone = "Asia/Kolkata")
    @Transactional
    public void run() {
        Result result = deleteExpired();
        log.info("Nightly clean-up: deleted {} refresh token(s) and {} invitation(s)",
                result.refreshTokens(), result.invitations());
    }

    record Result(int refreshTokens, int invitations) {
    }

    Result deleteExpired() {
        Timestamp cutoff = Timestamp.from(clock.instant().minus(RETENTION));
        int tokens = jdbc.update("DELETE FROM refresh_tokens WHERE expires_at < ?", cutoff);
        int invitations = jdbc.update("DELETE FROM organization_invitations WHERE expires_at < ?", cutoff);
        return new Result(tokens, invitations);
    }
}
