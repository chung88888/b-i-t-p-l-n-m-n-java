package com.gymmanagement.booking;

import static com.gymmanagement.booking.BookingRules.conflict;
import static com.gymmanagement.booking.BookingRules.missing;
import static com.gymmanagement.booking.BookingRules.timestamp;

import com.gymmanagement.booking.BookingDtos.PageRequest;
import com.gymmanagement.common.PageResponse;
import com.gymmanagement.common.PhaseActor;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class BookingRepository {
    private final JdbcClient database;

    BookingRepository(JdbcClient database) {
        this.database = database;
    }

    JdbcClient.StatementSpec sql(String query) {
        return database.sql(query);
    }

    boolean exists(String query, Map<String, ?> params) {
        return sql("SELECT EXISTS (" + query + ")")
            .params(params).query(Boolean.class).single();
    }

    <T> PageResponse<T> page(String select, String from, String order, Map<String, ?> params,
                              RowMapper<T> mapper, PageRequest request) {
        long count = sql("SELECT COUNT(*) " + from).params(params).query(Long.class).single();
        List<T> rows = sql(select + " " + from + " ORDER BY " + order + " LIMIT :limit OFFSET :offset")
            .params(params).param("limit", request.pageSize()).param("offset", request.offset()).query(mapper).list();
        return PageResponse.of(rows, request.page(), request.pageSize(), count);
    }

    String lockMember(long id) {
        return sql("SELECT status FROM members WHERE id = :id FOR UPDATE")
            .param("id", id).query(String.class).optional().orElseThrow(BookingRules::missing);
    }

    void lockTrainers(Long... ids) {
        Arrays.stream(ids).filter(java.util.Objects::nonNull).distinct().sorted().forEach(id ->
            sql("SELECT id FROM trainers WHERE id = :id FOR UPDATE").param("id", id)
                .query(Long.class).optional().orElseThrow(BookingRules::missing));
    }

    void lockRooms(Long... ids) {
        Arrays.stream(ids).filter(java.util.Objects::nonNull).distinct().sorted().forEach(id ->
            sql("SELECT id FROM rooms WHERE id = :id FOR UPDATE").param("id", id)
                .query(Long.class).optional().orElseThrow(BookingRules::missing));
    }

    void lockMembership(long id) {
        sql("SELECT id FROM member_memberships WHERE id = :id FOR UPDATE")
            .param("id", id).query(Long.class).optional().orElseThrow(BookingRules::missing);
    }

    void lockClass(long id) {
        sql("SELECT id FROM classes WHERE id = :id FOR UPDATE")
            .param("id", id).query(Long.class).optional().orElseThrow(BookingRules::missing);
    }

    long ownTrainer(PhaseActor actor) {
        if (!actor.has("ROLE_TRAINER")) {
            throw missing();
        }
        return sql("SELECT id FROM trainers WHERE user_id = :user AND status = 'ACTIVE'")
            .param("user", actor.userId()).query(Long.class).optional().orElseThrow(BookingRules::missing);
    }

    long ownMember(PhaseActor actor) {
        if (!actor.has("ROLE_MEMBER")) {
            throw missing();
        }
        return sql("SELECT id FROM members WHERE user_id = :user AND status = 'ACTIVE'")
            .param("user", actor.userId()).query(Long.class).optional().orElseThrow(BookingRules::missing);
    }

    void trainerScope(PhaseActor actor, long trainerId) {
        if (!actor.managesClub() && ownTrainer(actor) != trainerId) {
            throw missing();
        }
    }

    void requireTrainerActive(long id) {
        if (!exists("SELECT 1 FROM trainers WHERE id = :id AND status = 'ACTIVE'", Map.of("id", id))) {
            throw conflict("ILLEGAL_TRANSITION", "Huấn luyện viên đang ngừng hoạt động.");
        }
    }

    int roomCapacity(long id) {
        return sql("SELECT capacity FROM rooms WHERE id = :id AND status = 'ACTIVE'")
            .param("id", id).query(Integer.class).optional()
            .orElseThrow(() -> conflict("ILLEGAL_TRANSITION", "Phòng tập không còn hoạt động."));
    }

    void requireShift(long trainerId, Instant start, Instant end) {
        if (!exists("""
            SELECT 1 FROM trainer_schedules
            WHERE trainer_id = :trainer AND status = 'ACTIVE' AND starts_at <= :startAt AND ends_at >= :endAt
            """, Map.of("trainer", trainerId, "startAt", timestamp(start), "endAt", timestamp(end)))) {
            throw conflict("SLOT_CONFLICT", "Huấn luyện viên không có ca làm bao trọn khung giờ đã chọn.");
        }
    }

    void requireResourcesFree(long trainerId, Long roomId, Instant start, Instant end, Long excludeClass) {
        Map<String, Object> args = new HashMap<>();
        args.put("trainer", trainerId);
        argumentsForInterval(args, start, end);
        if (roomId != null) {
            args.put("room", roomId);
        }
        String resource = roomId == null ? "trainer_id = :trainer" : "(trainer_id = :trainer OR room_id = :room)";
        Map<String, Object> classArgs = new HashMap<>(args);
        String otherClass = "";
        if (excludeClass != null) {
            classArgs.put("exceptId", excludeClass);
            otherClass = " AND id <> :exceptId";
        }
        if (exists("SELECT 1 FROM classes WHERE " + resource +
            " AND status IN ('SCHEDULED', 'COMPLETED') AND starts_at < :endAt AND ends_at > :startAt" + otherClass, classArgs)
            || exists("SELECT 1 FROM pt_sessions WHERE " + resource +
                " AND status IN ('CONFIRMED', 'COMPLETED') AND starts_at < :endAt AND ends_at > :startAt", args)) {
            throw conflict("SLOT_CONFLICT", "Huấn luyện viên hoặc phòng tập trùng lịch.");
        }
    }

    void requireMemberFree(long memberId, Instant start, Instant end) {
        var args = Map.of("memberId", memberId, "startAt", timestamp(start), "endAt", timestamp(end));
        if (exists("""
            SELECT 1 FROM class_bookings b JOIN classes c ON c.id = b.class_id
            WHERE b.member_id = :memberId AND b.status IN ('CONFIRMED', 'ATTENDED') AND c.status <> 'CANCELLED'
                AND c.starts_at < :endAt AND c.ends_at > :startAt
            """, args) || exists("""
            SELECT 1 FROM pt_sessions WHERE member_id = :memberId AND status IN ('CONFIRMED', 'COMPLETED')
                AND starts_at < :endAt AND ends_at > :startAt
            """, args)) {
            throw conflict("SLOT_CONFLICT", "Hội viên đã có lịch trong khoảng thời gian này.");
        }
    }

    List<BookingTime> busy(long trainerId, Instant from, Instant to) {
        return sql("""
            SELECT starts_at, ends_at FROM classes WHERE trainer_id = :trainer AND status IN ('SCHEDULED','COMPLETED')
                AND starts_at < :endAt AND ends_at > :startAt
            UNION ALL
            SELECT starts_at, ends_at FROM pt_sessions WHERE trainer_id = :trainer AND status IN ('CONFIRMED','COMPLETED')
                AND starts_at < :endAt AND ends_at > :startAt
            """).param("trainer", trainerId).param("startAt", timestamp(from)).param("endAt", timestamp(to))
            .query((rs, n) -> new BookingTime(instant(rs, "starts_at"), instant(rs, "ends_at"))).list();
    }

    void audit(PhaseActor actor, String action, String objectType, long id, String reason) {
        sql("""
            INSERT INTO audit_logs (actor_user_id, action, object_type, object_id, outcome, metadata)
            VALUES (:actor, :action, :type, :id, 'SUCCESS', JSON_OBJECT('reason', :reason))
            """).param("actor", actor.userId()).param("action", action).param("type", objectType)
            .param("id", id).param("reason", reason, java.sql.Types.VARCHAR).update();
    }

    static Instant instant(ResultSet row, String column) throws SQLException {
        var value = row.getTimestamp(column);
        return value == null ? null : value.toInstant();
    }

    static void argumentsForInterval(Map<String, Object> args, Instant start, Instant end) {
        args.put("startAt", timestamp(start));
        args.put("endAt", timestamp(end));
    }
}
