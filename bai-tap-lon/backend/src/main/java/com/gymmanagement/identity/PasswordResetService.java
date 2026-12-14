package com.gymmanagement.identity;

import com.gymmanagement.common.ApiException;
import java.security.SecureRandom;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class PasswordResetService {

    private static final Duration REQUEST_TTL = Duration.ofHours(24);
    private static final Duration TOKEN_TTL = Duration.ofMinutes(10);
    private static final String PENDING = """
        FROM password_reset_requests r JOIN users u ON u.id = r.user_id
        WHERE r.handled_at IS NULL AND r.expires_at > :now AND u.status = 'ACTIVE'
        AND (:admin = TRUE OR (
            EXISTS (SELECT 1 FROM user_roles ur WHERE ur.user_id = u.id)
            AND NOT EXISTS (
                SELECT 1 FROM user_roles ur JOIN roles ro ON ro.id = ur.role_id
                WHERE ur.user_id = u.id AND ro.code NOT IN ('MEMBER', 'STAFF', 'TRAINER')
            )
        ))
        """;

    private final JdbcClient database;
    private final AccountRepository accounts;
    private final AccountCredentials credentials;
    private final PasswordEncoder passwords;
    private final IdentityAudit audit;
    private final Clock clock;
    private final SecureRandom random = new SecureRandom();

    PasswordResetService(JdbcClient database, AccountRepository accounts, AccountCredentials credentials,
                         PasswordEncoder passwords, IdentityAudit audit, Clock clock) {
        this.database = database;
        this.accounts = accounts;
        this.credentials = credentials;
        this.passwords = passwords;
        this.audit = audit;
        this.clock = clock;
    }

    @Transactional
    public void request(String email) {
        accounts.lockByEmail(AuthService.normalizeEmail(email)).filter(UserAccount::isActive).ifPresent(account -> {
            Timestamp now = Timestamp.from(clock.instant());
            boolean hasPending = database.sql("""
                SELECT COUNT(*) FROM password_reset_requests
                WHERE user_id = :userId AND handled_at IS NULL AND expires_at > :now
                """).param("userId", account.id()).param("now", now).query(Long.class).single() > 0;
            if (!hasPending) {
                database.sql("""
                    INSERT INTO password_reset_requests (user_id, expires_at) VALUES (:userId, :expiresAt)
                    """).param("userId", account.id()).param("expiresAt", Timestamp.from(now.toInstant().plus(REQUEST_TTL)))
                    .update();
            }
        });
    }

    @Transactional
    public Queue list(long actorId, boolean admin, int page, int pageSize) {
        if (page < 1 || pageSize < 1 || pageSize > 100) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "VALIDATION_ERROR", "Trang hoặc kích thước không hợp lệ.");
        }
        Timestamp now = Timestamp.from(clock.instant());
        long total = database.sql("SELECT COUNT(*) " + PENDING).param("admin", admin).param("now", now)
            .query(Long.class).single();
        List<RequestSummary> requested = database.sql("""
            SELECT r.id, r.user_id, u.email, u.display_name, r.created_at, r.expires_at
            """ + PENDING + " ORDER BY r.created_at DESC, r.id DESC LIMIT :limit OFFSET :offset")
            .param("admin", admin).param("now", now)
            .param("limit", pageSize).param("offset", (long) (page - 1) * pageSize)
            .query((row, idx) -> new RequestSummary(row.getString("id"), row.getString("user_id"),
                row.getString("email"), row.getString("display_name"),
                row.getTimestamp("created_at").toInstant(), row.getTimestamp("expires_at").toInstant()))
            .list();
        audit.record(actorId, "PASSWORD_RESET_QUEUE_VIEWED", "PASSWORD_RESET_REQUEST", null);
        return new Queue(requested, new Pagination(page, pageSize, total, (total + pageSize - 1) / pageSize));
    }

    @Transactional
    public Grant grant(long requestId, long actorId, boolean admin) {
        long targetId = database.sql("SELECT user_id FROM password_reset_requests WHERE id = :id")
            .param("id", requestId).query(Long.class).optional().orElseThrow(PasswordResetService::missingRequest);
        UserAccount target = accounts.lockById(targetId).filter(UserAccount::isActive)
            .orElseThrow(PasswordResetService::missingRequest);
        if (!admin && !manageable(target)) {
            throw missingRequest();
        }

        Instant now = clock.instant();
        int updated = database.sql("""
            UPDATE password_reset_requests SET handled_at = :now, handled_by_user_id = :actor
            WHERE id = :id AND handled_at IS NULL AND expires_at > :now
            """).param("now", Timestamp.from(now)).param("actor", actorId).param("id", requestId).update();
        if (updated != 1) {
            throw missingRequest();
        }

        credentials.expireResetTokens(targetId, now);
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        Instant expires = now.plus(TOKEN_TTL);
        database.sql("""
            INSERT INTO password_reset_tokens (user_id, request_id, token_hash, expires_at)
            VALUES (:user, :request, :hash, :expires)
            """).param("user", targetId).param("request", requestId)
            .param("hash", AuthService.hashCredential(token)).param("expires", Timestamp.from(expires))
            .update();
        audit.record(actorId, "PASSWORD_RESET_GRANTED", "PASSWORD_RESET_REQUEST", requestId);
        return new Grant(token, expires);
    }

    @Transactional
    public void reset(String token, String newPassword) {
        AuthService.checkPasswordLength(newPassword);
        String hash = AuthService.hashCredential(token);
        long userId = database.sql("SELECT user_id FROM password_reset_tokens WHERE token_hash = :hash")
            .param("hash", hash).query(Long.class).optional().orElseThrow(PasswordResetService::invalidToken);
        UserAccount account = accounts.lockById(userId).filter(UserAccount::isActive)
            .orElseThrow(PasswordResetService::invalidToken);
        Instant now = clock.instant();
        int used = database.sql("""
            UPDATE password_reset_tokens SET used_at = :now
            WHERE token_hash = :hash AND used_at IS NULL AND expires_at > :now
            """).param("now", Timestamp.from(now)).param("hash", hash).update();
        if (used != 1) {
            throw invalidToken();
        }
        account.changePassword(passwords.encode(newPassword));
        credentials.revokeAll(account.id(), now);
        audit.record(account.id(), "PASSWORD_RESET", "USER", account.id());
    }

    private static boolean manageable(UserAccount account) {
        return !account.roles().isEmpty() && account.roles().stream().map(Role::code)
            .allMatch(code -> code.equals("MEMBER") || code.equals("TRAINER") || code.equals("STAFF"));
    }

    private static ApiException missingRequest() {
        return new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "Không tìm thấy yêu cầu đặt lại mật khẩu.");
    }

    private static ApiException invalidToken() {
        return new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "INVALID_RESET_TOKEN",
            "Mã đặt lại mật khẩu không hợp lệ hoặc đã hết hạn.");
    }

    record RequestSummary(String id, String userId, String email, String fullName, Instant createdAt, Instant expiresAt) {}

    record Queue(List<RequestSummary> data, Pagination pagination) {}

    record Pagination(int page, int pageSize, long totalItems, long totalPages) {}

    record Grant(String resetToken, Instant expiresAt) {}
}
