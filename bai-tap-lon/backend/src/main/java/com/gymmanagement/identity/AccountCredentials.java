package com.gymmanagement.identity;

import java.sql.Timestamp;
import java.time.Instant;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class AccountCredentials {

    private final AuthSessionRepository sessions;
    private final JdbcClient database;

    AccountCredentials(AuthSessionRepository sessions, JdbcClient database) {
        this.sessions = sessions;
        this.database = database;
    }

    void revokeAll(long userId, Instant now) {
        sessions.revokeAll(userId, now);
        expireResetTokens(userId, now);
        database.sql("""
            UPDATE password_reset_requests SET expires_at = :now
            WHERE user_id = :userId AND handled_at IS NULL AND expires_at > :now
            """).param("now", Timestamp.from(now)).param("userId", userId).update();
    }

    void expireResetTokens(long userId, Instant now) {
        database.sql("""
            UPDATE password_reset_tokens SET expires_at = :now
            WHERE user_id = :userId AND used_at IS NULL AND expires_at > :now
            """).param("now", Timestamp.from(now)).param("userId", userId).update();
    }
}
