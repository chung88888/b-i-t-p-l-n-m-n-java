package com.gymmanagement.access;

import com.gymmanagement.common.ApiException;
import com.gymmanagement.common.PageResponse;
import com.gymmanagement.common.PhaseActor;
import com.gymmanagement.common.SqlWrite;
import com.gymmanagement.members.MemberDirectory;
import com.gymmanagement.membership.EntitlementService;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
class CheckinService {

    private static final Duration QR_TTL = Duration.ofMinutes(2);
    private static final LocalDate EARLIEST_FILTER = LocalDate.of(1900, 1, 1);
    private static final LocalDate LATEST_FILTER = LocalDate.of(9998, 12, 31);
    private static final String SELECT_CHECKIN = """
        SELECT c.id, c.member_id, c.membership_id, c.checked_in_at, c.method, c.request_fingerprint,
               m.code AS member_code, m.full_name AS member_name
        FROM checkins c JOIN members m ON m.id = c.member_id
        """;
    private static final String FILTERS = """
        WHERE (:memberId IS NULL OR c.member_id = :memberId)
          AND (:fromAt IS NULL OR c.checked_in_at >= :fromAt)
          AND (:untilAt IS NULL OR c.checked_in_at < :untilAt)
        """;

    private final JdbcClient database;
    private final MemberDirectory members;
    private final EntitlementService entitlements;
    private final Clock clock;
    private final SecureRandom random = new SecureRandom();

    CheckinService(JdbcClient database, MemberDirectory members, EntitlementService entitlements, Clock clock) {
        this.database = database;
        this.members = members;
        this.entitlements = entitlements;
        this.clock = clock;
    }

    @Transactional
    public CheckinDtos.QrCredential issue(long memberId, PhaseActor actor) {
        if (!actor.has("ROLE_MEMBER")) {
            throw forbidden();
        }
        MemberDirectory.Identity member = members.lock(memberId);
        if (!member.ownedBy(actor.userId())) {
            throw MemberDirectory.notFound();
        }
        if (!member.status().equals("ACTIVE")) {
            throw new ApiException(HttpStatus.CONFLICT, "MEMBER_INACTIVE", "Hội viên đang ngừng hoạt động.");
        }

        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String qr = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        Instant expiresAt = now().plus(QR_TTL);
        database.sql("""
            INSERT INTO checkin_credentials (member_id, token_hash, expires_at)
            VALUES (:memberId, :hash, :expiresAt)
            """).param("memberId", memberId).param("hash", hash(qr)).param("expiresAt", utc(expiresAt)).update();
        return new CheckinDtos.QrCredential(qr, expiresAt);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public CheckinDtos.Summary checkin(CheckinDtos.Write input, UUID key, PhaseActor actor) {
        requireOperator(actor);
        String credential = input.credential().strip();
        boolean qr = input.method() == CheckinDtos.Method.DEMO_QR;
        if (!qr) {
            credential = credential.toUpperCase(Locale.ROOT);
        }
        String fingerprint = hash(input.method().name() + ":" + credential);
        Optional<CheckinDtos.Summary> previous = replay(actor.userId(), key, fingerprint);
        if (previous.isPresent()) {
            return previous.get();
        }

        String tokenHash = qr ? hash(credential) : null;
        long memberId = qr ? memberIdForQr(credential, tokenHash)
            : members.idForCode(credential).orElseThrow(MemberDirectory::notFound);
        members.lock(memberId);

        previous = replay(actor.userId(), key, fingerprint);
        if (previous.isPresent()) {
            return previous.get();
        }
        Instant checkedInAt = now();
        Long qrId = qr ? validCredential(memberId, tokenHash, checkedInAt) : null;
        long membershipId = entitlements.require(memberId, "GYM", checkedInAt, checkedInAt.plusNanos(1));
        long id;
        try {
            id = SqlWrite.insert(database.sql("""
                INSERT INTO checkins (member_id, membership_id, checked_by_user_id, credential_id,
                    checked_in_at, method, request_key, request_fingerprint)
                VALUES (:memberId, :membershipId, :actor, :credentialId, :checkedAt, :method, :requestKey, :fingerprint)
                """).param("memberId", memberId).param("membershipId", membershipId)
                .param("actor", actor.userId()).param("credentialId", qrId).param("checkedAt", utc(checkedInAt))
                .param("method", input.method().name()).param("requestKey", key.toString()).param("fingerprint", fingerprint));
        } catch (DuplicateKeyException concurrentWrite) {
            return replay(actor.userId(), key, fingerprint).orElseThrow(() -> concurrentWrite);
        }
        if (qrId != null) {
            int consumed = database.sql("""
                UPDATE checkin_credentials SET used_at = :now
                WHERE id = :id AND used_at IS NULL AND expires_at > :now
                """)
                .param("now", utc(checkedInAt)).param("id", qrId).update();
            if (consumed != 1) {
                throw invalidQr();
            }
        }
        return database.sql(SELECT_CHECKIN + " WHERE c.id = :id").param("id", id)
            .query((row, index) -> summary(row)).single();
    }

    @Transactional(readOnly = true)
    public PageResponse<CheckinDtos.Summary> history(PhaseActor actor, Long memberId,
        LocalDate from, LocalDate to, int page, int pageSize, boolean ownsRoute) {
        if (ownsRoute) {
            if (!isOperator(actor) && !actor.has("ROLE_MEMBER")) {
                throw forbidden();
            }
            var member = members.find(memberId);
            if (!isOperator(actor) && !member.ownedBy(actor.userId())) {
                throw MemberDirectory.notFound();
            }
        } else {
            requireOperator(actor);
        }
        int offset = PageResponse.offset(page, pageSize);
        if ((memberId != null && memberId <= 0) || !validDate(from) || !validDate(to)
                || (from != null && to != null && from.isAfter(to))) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "VALIDATION_ERROR",
                "Khoảng ngày hoặc mã hội viên không hợp lệ.");
        }
        LocalDateTime fromAt = localStartUtc(from);
        LocalDateTime untilAt = localStartUtc(to == null ? null : to.plusDays(1));
        long total = filters(database.sql("SELECT COUNT(*) FROM checkins c " + FILTERS), memberId, fromAt, untilAt)
            .query(Long.class).single();
        List<CheckinDtos.Summary> rows = filters(database.sql(SELECT_CHECKIN + FILTERS
                + " ORDER BY c.checked_in_at DESC, c.id DESC LIMIT :limit OFFSET :offset"), memberId, fromAt, untilAt)
            .param("limit", pageSize).param("offset", offset)
            .query((row, index) -> summary(row)).list();
        return PageResponse.of(rows, page, pageSize, total);
    }

    @Transactional
    public void recordDenial(PhaseActor actor, String reasonCode) {
        database.sql("""
            INSERT INTO audit_logs (actor_user_id, action, object_type, outcome)
            VALUES (:actor, 'CHECKIN_DENIED', 'CHECKIN', :reason)
            """).param("actor", actor.userId()).param("reason", reasonCode).update();
    }

    private long memberIdForQr(String credential, String tokenHash) {
        if (!credential.matches("[A-Za-z0-9_-]{43}")) {
            throw invalidQr();
        }
        return database.sql("SELECT member_id FROM checkin_credentials WHERE token_hash = :hash")
            .param("hash", tokenHash).query(Long.class).optional().orElseThrow(CheckinService::invalidQr);
    }

    private long validCredential(long memberId, String tokenHash, Instant now) {
        return database.sql("""
            SELECT id FROM checkin_credentials WHERE member_id = :memberId AND token_hash = :hash
            AND used_at IS NULL AND expires_at > :now
            """).param("memberId", memberId).param("hash", tokenHash).param("now", utc(now))
            .query(Long.class).optional().orElseThrow(CheckinService::invalidQr);
    }

    private Optional<CheckinDtos.Summary> replay(long actorId, UUID key, String fingerprint) {
        return database.sql(SELECT_CHECKIN + " WHERE c.checked_by_user_id = :actor AND c.request_key = :requestKey")
            .param("actor", actorId).param("requestKey", key.toString())
            .query((row, index) -> {
                if (!fingerprint.equals(row.getString("request_fingerprint"))) {
                    throw new ApiException(HttpStatus.CONFLICT, "IDEMPOTENCY_CONFLICT",
                        "Mã gửi lại đã được dùng cho lượt check-in khác.");
                }
                return summary(row);
            }).optional();
    }

    private static CheckinDtos.Summary summary(ResultSet row) throws SQLException {
        return new CheckinDtos.Summary(row.getString("id"), row.getString("member_id"), row.getString("membership_id"),
            row.getString("member_code"), row.getString("member_name"),
            row.getObject("checked_in_at", LocalDateTime.class).toInstant(ZoneOffset.UTC),
            CheckinDtos.Method.valueOf(row.getString("method")));
    }

    private static JdbcClient.StatementSpec filters(JdbcClient.StatementSpec sql, Long memberId,
        LocalDateTime fromAt, LocalDateTime untilAt) {
        return sql.param("memberId", memberId).param("fromAt", fromAt).param("untilAt", untilAt);
    }

    private static boolean validDate(LocalDate date) {
        return date == null || (!date.isBefore(EARLIEST_FILTER) && !date.isAfter(LATEST_FILTER));
    }

    private static LocalDateTime localStartUtc(LocalDate date) {
        return date == null ? null : utc(date.atStartOfDay(MemberDirectory.CLUB_ZONE).toInstant());
    }

    private static LocalDateTime utc(Instant instant) {
        return LocalDateTime.ofInstant(instant, ZoneOffset.UTC);
    }

    private Instant now() {
        return clock.instant().truncatedTo(ChronoUnit.MICROS);
    }

    private static String hash(String text) {
        try {
            byte[] bytes = MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(bytes);
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    private static boolean isOperator(PhaseActor actor) {
        return actor.managesClub() || (actor.has("ROLE_STAFF") && actor.has("CHECKIN_WRITE"));
    }

    private static void requireOperator(PhaseActor actor) {
        if (!isOperator(actor)) {
            throw forbidden();
        }
    }

    private static ApiException invalidQr() {
        return new ApiException(HttpStatus.CONFLICT, "INVALID_CHECKIN_CREDENTIAL",
            "Mã QR không hợp lệ, đã hết hạn hoặc đã được sử dụng.");
    }

    private static ApiException forbidden() {
        return new ApiException(HttpStatus.FORBIDDEN, "FORBIDDEN", "Bạn không có quyền thực hiện thao tác check-in.");
    }
}
