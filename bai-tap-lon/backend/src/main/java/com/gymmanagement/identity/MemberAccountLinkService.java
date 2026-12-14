package com.gymmanagement.identity;

import com.gymmanagement.common.ApiException;
import com.gymmanagement.common.PhaseActor;
import java.security.SecureRandom;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Objects;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
class MemberAccountLinkService {
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final String PROFILES = "SELECT id, user_id, status, email FROM members ";
    private static final String HISTORY = """
        SELECT CASE WHEN EXISTS(SELECT 1 FROM member_memberships WHERE member_id = :id)
          OR EXISTS(SELECT 1 FROM health_records WHERE member_id = :id)
          OR EXISTS(SELECT 1 FROM checkins WHERE member_id = :id)
          OR EXISTS(SELECT 1 FROM trainer_assignments WHERE member_id = :id)
          OR EXISTS(SELECT 1 FROM class_bookings WHERE member_id = :id)
          OR EXISTS(SELECT 1 FROM pt_sessions WHERE member_id = :id)
          OR EXISTS(SELECT 1 FROM orders WHERE member_id = :id)
          OR EXISTS(SELECT 1 FROM food_orders WHERE member_id = :id)
        THEN 1 ELSE 0 END
        """;

    private final JdbcClient db;
    private final AccountRepository accounts;
    private final AccountCredentials credentials;
    private final IdentityAudit audit;
    private final Clock clock;

    MemberAccountLinkService(JdbcClient db, AccountRepository accounts, AccountCredentials credentials,
                             IdentityAudit audit, Clock clock) {
        this.db = db;
        this.accounts = accounts;
        this.credentials = credentials;
        this.audit = audit;
        this.clock = clock;
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public LinkCode issue(PhaseActor actor, long memberId) {
        actor.requireOperator();
        Profile profile = db.sql(PROFILES + "WHERE id = :id FOR UPDATE").param("id", memberId)
            .query(Profile.class).optional().orElseThrow(() ->
                new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "Không tìm thấy hồ sơ hội viên."));
        if (!profile.status().equals("ACTIVE") || profile.userId() != null
            || profile.email() == null || profile.email().isBlank()) {
            throw new ApiException(HttpStatus.CONFLICT, "MEMBER_LINK_NOT_AVAILABLE",
                "Cần hồ sơ đang hoạt động, có email và chưa liên kết tài khoản.");
        }
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        String code = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        Instant expires = clock.instant().plusSeconds(600);
        db.sql("DELETE FROM member_account_link_codes WHERE member_id = :id").param("id", memberId).update();
        db.sql("""
            INSERT INTO member_account_link_codes (member_id, code_hash, email, expires_at)
            VALUES (:id, :hash, :email, :expires)
            """).param("id", memberId).param("hash", AuthService.hashCredential(code))
            .param("email", AuthService.normalizeEmail(profile.email())).param("expires", Timestamp.from(expires)).update();
        audit.record(actor.userId(), "MEMBER_LINK_CODE_ISSUED", "MEMBER", memberId);
        return new LinkCode(code, expires);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void redeem(PhaseActor actor, String code) {
        UserAccount account = accounts.lockById(actor.userId())
            .filter(UserAccount::isActive).orElseThrow(MemberAccountLinkService::forbidden);
        if (account.roles().stream().noneMatch(role -> role.code().equals("MEMBER"))) throw forbidden();
        String hash = AuthService.hashCredential(code);
        long targetId = db.sql("""
            SELECT member_id FROM member_account_link_codes
            WHERE code_hash = :hash AND email = :email AND used_at IS NULL AND expires_at > :now
            """).param("hash", hash).param("email", account.email()).param("now", Timestamp.from(clock.instant()))
            .query(Long.class).optional().orElseThrow(MemberAccountLinkService::invalidCode);

        List<Profile> locked = db.sql(PROFILES + "WHERE id = :target OR user_id = :user ORDER BY id FOR UPDATE")
            .param("target", targetId).param("user", account.id()).query(Profile.class).list();
        Profile target = locked.stream().filter(profile -> profile.id() == targetId && profile.userId() == null
            && profile.status().equals("ACTIVE") && profile.email() != null
            && AuthService.normalizeEmail(profile.email()).equals(account.email())).findFirst()
            .orElseThrow(MemberAccountLinkService::invalidCode);
        Profile current = locked.stream().filter(profile -> Objects.equals(profile.userId(), account.id())
            && profile.status().equals("ACTIVE")).findFirst().orElseThrow(MemberAccountLinkService::reviewRequired);

        Instant now = clock.instant();
        int consumed = db.sql("""
            UPDATE member_account_link_codes SET used_at = :now
            WHERE member_id = :id AND code_hash = :hash AND used_at IS NULL AND expires_at > :now
            """).param("id", target.id()).param("hash", hash).param("now", Timestamp.from(now)).update();
        if (consumed != 1) throw invalidCode();
        if (db.sql(HISTORY).param("id", current.id()).query(Integer.class).single() != 0) throw reviewRequired();

        db.sql("UPDATE members SET user_id = NULL, status = 'ARCHIVED' WHERE id = :id")
            .param("id", current.id()).update();
        db.sql("UPDATE members SET user_id = :user WHERE id = :id")
            .param("user", account.id()).param("id", target.id()).update();
        credentials.revokeAll(account.id(), now);
        audit.record(account.id(), "MEMBER_LINK_PLACEHOLDER_ARCHIVED", "MEMBER", current.id());
        audit.record(account.id(), "MEMBER_ACCOUNT_LINKED", "MEMBER", target.id());
    }

    private static ApiException forbidden() {
        return new ApiException(HttpStatus.FORBIDDEN, "FORBIDDEN", "Chỉ tài khoản hội viên mới có thể liên kết hồ sơ.");
    }

    private static ApiException invalidCode() {
        return new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "INVALID_MEMBER_LINK_CODE",
            "Mã liên kết không hợp lệ, đã dùng hoặc đã hết hạn.");
    }

    private static ApiException reviewRequired() {
        return new ApiException(HttpStatus.CONFLICT, "MEMBER_LINK_REVIEW_REQUIRED",
            "Hồ sơ hiện tại cần nhân viên đối chiếu trước khi liên kết.");
    }

    private record Profile(long id, Long userId, String status, String email) {}
    record LinkCode(String code, Instant expiresAt) {}
}
