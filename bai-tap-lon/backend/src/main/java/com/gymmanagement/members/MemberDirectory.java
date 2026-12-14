package com.gymmanagement.members;

import com.gymmanagement.common.ApiException;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Optional;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

/** Member identity and ownership checks shared by CRM and access control. */
@Service
public class MemberDirectory {

    public static final ZoneId CLUB_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    private final JdbcClient database;
    private final Clock clock;

    MemberDirectory(JdbcClient database, Clock clock) {
        this.database = database;
        this.clock = clock;
    }

    public Identity find(long memberId) {
        return identity(memberId, false);
    }

    public Identity lock(long memberId) {
        return identity(memberId, true);
    }

    public Optional<Long> idForCode(String code) {
        return database.sql("SELECT id FROM members WHERE code = :code")
            .param("code", code).query(Long.class).optional();
    }

    public boolean isAssignedTrainer(long memberId, long userId) {
        return database.sql("""
            SELECT COUNT(*) FROM trainer_assignments a
            JOIN trainers t ON t.id = a.trainer_id
            JOIN members m ON m.id = a.member_id
            WHERE a.member_id = :memberId AND t.user_id = :userId AND t.status = 'ACTIVE'
            AND m.status = 'ACTIVE' AND a.starts_on <= :today
            AND (a.ends_on IS NULL OR a.ends_on >= :today)
            """).param("memberId", memberId).param("userId", userId)
            .param("today", LocalDate.now(clock.withZone(CLUB_ZONE))).query(Long.class).single() > 0;
    }

    public static ApiException notFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "Không tìm thấy hội viên.");
    }

    private Identity identity(long memberId, boolean lock) {
        return database.sql("""
            SELECT id, user_id, code, full_name, status FROM members WHERE id = :id
            """ + (lock ? " FOR UPDATE" : ""))
            .param("id", memberId)
            .query((row, index) -> new Identity(row.getLong("id"), row.getObject("user_id", Long.class),
                row.getString("code"), row.getString("full_name"), row.getString("status")))
            .optional().orElseThrow(MemberDirectory::notFound);
    }

    public record Identity(long id, Long userId, String code, String fullName, String status) {
        public boolean ownedBy(long actorId) {
            return userId != null && userId == actorId && !status.equals("ARCHIVED");
        }
    }
}
