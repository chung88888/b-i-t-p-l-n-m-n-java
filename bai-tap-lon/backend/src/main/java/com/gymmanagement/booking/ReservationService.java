package com.gymmanagement.booking;

import static com.gymmanagement.booking.BookingRepository.instant;
import static com.gymmanagement.booking.BookingRules.conflict;
import static com.gymmanagement.booking.BookingRules.future;
import static com.gymmanagement.booking.BookingRules.id;
import static com.gymmanagement.booking.BookingRules.interval;
import static com.gymmanagement.booking.BookingRules.invalid;
import static com.gymmanagement.booking.BookingRules.missing;
import static com.gymmanagement.booking.BookingRules.timestamp;

import com.gymmanagement.booking.BookingDtos.Attendance;
import com.gymmanagement.booking.BookingDtos.Booking;
import com.gymmanagement.booking.BookingDtos.GroupClass;
import com.gymmanagement.booking.BookingDtos.HistoryFilters;
import com.gymmanagement.booking.BookingDtos.PageRequest;
import com.gymmanagement.booking.BookingDtos.PtWrite;
import com.gymmanagement.common.PageResponse;
import com.gymmanagement.common.PhaseActor;
import com.gymmanagement.common.SqlWrite;
import com.gymmanagement.membership.EntitlementService;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
class ReservationService {
    private static final ZoneId CLUB_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final String CLASS_BOOKINGS = """
        SELECT b.id, b.member_id, b.membership_id, b.status, b.class_id, c.trainer_id,
            c.room_id, c.starts_at, c.ends_at, c.name AS title, c.class_type AS type,
            t.full_name AS trainer_name, m.full_name AS member_name
        FROM class_bookings b JOIN classes c ON c.id = b.class_id
        JOIN trainers t ON t.id = c.trainer_id JOIN members m ON m.id = b.member_id
        """;
    private static final String PT_BOOKINGS = """
        SELECT p.id, p.member_id, p.membership_id, p.status, CAST(NULL AS SIGNED) AS class_id, p.trainer_id,
            p.room_id, p.starts_at, p.ends_at, 'Huấn luyện cá nhân' AS title, 'PT' AS type,
            t.full_name AS trainer_name, m.full_name AS member_name
        FROM pt_sessions p JOIN trainers t ON t.id = p.trainer_id JOIN members m ON m.id = p.member_id
        """;
    private static final String ACTIVE_MEMBER = "ACTIVE";
    private final BookingRepository store;
    private final BookingScheduleService schedules;
    private final EntitlementService entitlements;
    private final Clock clock;

    ReservationService(BookingRepository store, BookingScheduleService schedules, EntitlementService entitlements,
                       Clock clock) {
        this.store = store;
        this.schedules = schedules;
        this.entitlements = entitlements;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public PageResponse<Booking> listClassBookings(PhaseActor actor, long classId, PageRequest page) {
        GroupClass group = schedules.groupClass(classId);
        if (!actor.isOperator()) {
            store.trainerScope(actor, id(group.trainerId()));
        }
        return store.page("SELECT *", "FROM (" + CLASS_BOOKINGS + " WHERE b.class_id = :classId) bookings",
            "member_name, id", Map.of("classId", classId), (row, n) -> readBooking(row), page);
    }

    @Transactional(readOnly = true)
    public PageResponse<Booking> listPtSessions(PhaseActor actor, HistoryFilters filters, PageRequest page) {
        Long owner = filters.memberId();
        Long trainer = filters.trainerId();
        if (!actor.isOperator()) {
            if (actor.has("ROLE_TRAINER")) {
                trainer = scopedId(trainer, store.ownTrainer(actor));
            } else {
                owner = scopedId(owner, store.ownMember(actor));
            }
        }
        return listHistory(PT_BOOKINGS, new HistoryFilters(owner, trainer, filters.from(), filters.to(), filters.status()), page);
    }

    @Transactional(readOnly = true)
    public PageResponse<Booking> listMemberBookings(PhaseActor actor, long member, HistoryFilters filters, PageRequest page) {
        Long trainer = null;
        if (!actor.isOperator()) {
            if (actor.has("ROLE_MEMBER") && ownsMember(actor, member)) {
                trainer = null;
            } else if (actor.has("ROLE_TRAINER")) {
                trainer = store.ownTrainer(actor);
            } else {
                throw missing();
            }
        }
        if (trainer == null && !store.exists("SELECT 1 FROM members WHERE id = :id", Map.of("id", member))) {
            throw missing();
        }
        return listHistory(CLASS_BOOKINGS + " UNION ALL " + PT_BOOKINGS,
            new HistoryFilters(member, trainer, filters.from(), filters.to(), filters.status()), page);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Booking reserveClass(PhaseActor actor, long classId, Long requestedMember) {
        long member = memberForWrite(actor, requestedMember);
        lockActiveMember(actor, member);
        GroupClass group = lockClassResources(classId);
        Optional<Booking> previous = store.sql(CLASS_BOOKINGS + " WHERE b.class_id = :classId AND b.member_id = :member")
            .param("classId", classId).param("member", member).query((row, n) -> readBooking(row)).optional();
        if (previous.filter(booking -> "CONFIRMED".equals(booking.status())).isPresent()) {
            return previous.get();
        }
        BookingScheduleService.requiresScheduled(group);
        future(group.startAt(), clock.instant());
        if (previous.filter(booking -> !"CANCELLED".equals(booking.status())).isPresent()) {
            throw conflict("ILLEGAL_TRANSITION", "Lịch tập đã được ghi nhận điểm danh.");
        }
        if (group.bookedCount() >= group.capacity()) {
            throw conflict("CAPACITY_EXCEEDED", "Lớp đã hết chỗ.");
        }

        store.requireTrainerActive(id(group.trainerId()));
        store.roomCapacity(id(group.roomId()));
        store.requireShift(id(group.trainerId()), group.startAt(), group.endAt());
        store.requireMemberFree(member, group.startAt(), group.endAt());
        long membership = entitlements.require(member, group.type(), group.startAt(), group.endAt());
        store.lockMembership(membership);
        store.lockClass(classId);

        long bookingId;
        if (previous.isPresent()) {
            bookingId = id(previous.get().id());
            store.sql("""
                UPDATE class_bookings SET membership_id = :membership, status = 'CONFIRMED',
                    marked_by_user_id = NULL, marked_at = NULL WHERE id = :id
                """).param("membership", membership).param("id", bookingId).update();
        } else {
            bookingId = SqlWrite.insert(store.sql("""
                INSERT INTO class_bookings (class_id, member_id, membership_id)
                VALUES (:classId, :member, :membership)
                """).param("classId", classId).param("member", member).param("membership", membership));
        }
        store.audit(actor, "CLASS_BOOKING_CONFIRMED", "CLASS_BOOKING", bookingId, null);
        return booking(false, bookingId);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Booking reservePt(PhaseActor actor, PtWrite input) {
        interval(input.startAt(), input.endAt());
        long member = memberForWrite(actor, input.memberId());
        lockActiveMember(actor, member);
        store.lockTrainers(input.trainerId());
        store.lockRooms(input.roomId());

        Optional<Booking> existing = store.sql(PT_BOOKINGS + """
            WHERE p.trainer_id = :trainer AND p.member_id = :member AND p.room_id <=> :room
                AND p.starts_at = :startAt AND p.ends_at = :endAt AND p.status = 'CONFIRMED'
            """).param("trainer", input.trainerId()).param("member", member).param("room", input.roomId(), Types.BIGINT)
            .param("startAt", timestamp(input.startAt())).param("endAt", timestamp(input.endAt()))
            .query((row, n) -> readBooking(row)).optional();
        if (existing.isPresent()) {
            return existing.get();
        }
        future(input.startAt(), clock.instant());
        store.requireTrainerActive(input.trainerId());
        if (input.roomId() != null) {
            store.roomCapacity(input.roomId());
        }
        store.requireShift(input.trainerId(), input.startAt(), input.endAt());
        store.requireResourcesFree(input.trainerId(), input.roomId(), input.startAt(), input.endAt(), null);
        store.requireMemberFree(member, input.startAt(), input.endAt());
        long membership = entitlements.require(member, "PT", input.startAt(), input.endAt());
        store.lockMembership(membership);

        long booking = SqlWrite.insert(store.sql("""
            INSERT INTO pt_sessions (trainer_id, room_id, member_id, membership_id, starts_at, ends_at)
            VALUES (:trainer, :room, :member, :membership, :startAt, :endAt)
            """).param("trainer", input.trainerId()).param("room", input.roomId(), Types.BIGINT)
            .param("member", member).param("membership", membership).param("startAt", timestamp(input.startAt()))
            .param("endAt", timestamp(input.endAt())));
        store.audit(actor, "PT_SESSION_CONFIRMED", "PT_SESSION", booking, null);
        return booking(true, booking);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Booking cancel(PhaseActor actor, boolean pt, long bookingId, String reason) {
        Booking current = lockBooking(pt, bookingId);
        if (!actor.isOperator() && !(pt && actor.has("ROLE_TRAINER")
                && store.ownTrainer(actor) == id(current.trainerId()))
            && !(actor.has("ROLE_MEMBER") && ownsMember(actor, id(current.memberId())))) {
            throw missing();
        }
        if ("CANCELLED".equals(current.status())) {
            return current;
        }
        requiresConfirmed(current);
        future(current.startAt(), clock.instant());
        String table = pt ? "pt_sessions" : "class_bookings";
        store.sql("UPDATE " + table + " SET status = 'CANCELLED' WHERE id = :id").param("id", bookingId).update();
        store.audit(actor, pt ? "PT_SESSION_CANCELLED" : "CLASS_BOOKING_CANCELLED", pt ? "PT_SESSION" : "CLASS_BOOKING",
            bookingId, reason);
        return booking(pt, bookingId);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Booking markAttendance(PhaseActor actor, boolean pt, long bookingId, Attendance attendance) {
        if (pt && attendance == Attendance.ATTENDED || !pt && attendance == Attendance.COMPLETED) {
            throw invalid("Trạng thái điểm danh không tương thích với loại lịch tập.");
        }
        Booking current = lockBooking(pt, bookingId);
        if (!actor.isOperator()) {
            store.trainerScope(actor, id(current.trainerId()));
        }
        if (attendance.name().equals(current.status())) {
            return current;
        }
        requiresConfirmed(current);
        Instant now = clock.instant();
        if (now.isBefore(current.startAt())) {
            throw conflict("ILLEGAL_TRANSITION", "Chỉ điểm danh được sau khi lịch bắt đầu.");
        }
        if (pt) {
            finishPt(actor, current, attendance, now);
        } else {
            store.sql("""
                UPDATE class_bookings SET status = :status, marked_by_user_id = :actor, marked_at = :marked
                WHERE id = :id
                """).param("status", attendance.name()).param("actor", actor.userId()).param("marked", timestamp(now))
                .param("id", bookingId).update();
        }
        store.audit(actor, pt ? "PT_SESSION_ATTENDANCE" : "CLASS_BOOKING_ATTENDANCE",
            pt ? "PT_SESSION" : "CLASS_BOOKING", bookingId, attendance.name());
        return booking(pt, bookingId);
    }

    private void finishPt(PhaseActor actor, Booking current, Attendance attendance, Instant now) {
        BigDecimal commission = attendance == Attendance.COMPLETED ? commission(current, now) : null;
        store.sql("""
            UPDATE pt_sessions SET status = :status, completed_by_user_id = :actor,
                completed_at = :completed, commission_amount = :commission
            WHERE id = :id
            """).param("status", attendance.name()).param("actor", actor.userId()).param("completed", timestamp(now))
            .param("commission", commission, Types.DECIMAL).param("id", id(current.id())).update();
    }

    private BigDecimal commission(Booking current, Instant now) {
        var pricing = store.sql("""
            SELECT CAST(JSON_UNQUOTE(JSON_EXTRACT(m.plan_snapshot, '$.priceVnd')) AS DECIMAL(19, 0)) AS price,
                CAST(JSON_UNQUOTE(JSON_EXTRACT(m.plan_snapshot, '$.ptSessions')) AS SIGNED) AS sessions,
                COALESCE((
                    SELECT p.pt_commission_rate FROM trainer_compensation_settings p
                    WHERE p.trainer_id = :trainer AND p.effective_from <= :today
                    ORDER BY p.effective_from DESC LIMIT 1
                ), 0) AS rate
            FROM member_memberships m WHERE m.id = :membership
            """).param("trainer", id(current.trainerId())).param("today", now.atZone(CLUB_ZONE).toLocalDate())
            .param("membership", id(current.membershipId()))
            .query((row, n) -> new PtPricing(row.getBigDecimal("price"), row.getInt("sessions"), row.getBigDecimal("rate")))
            .single();
        if (pricing.price() == null || pricing.sessions() <= 0) {
            throw conflict("ILLEGAL_TRANSITION", "Gói PT thiếu thông tin giá tại thời điểm bán.");
        }
        BigDecimal denominator = BigDecimal.valueOf(pricing.sessions()).movePointRight(2);
        return pricing.price().multiply(pricing.rate()).divide(denominator, 0, RoundingMode.HALF_UP);
    }

    private GroupClass lockClassResources(long classId) {
        GroupClass first = schedules.groupClass(classId);
        store.lockTrainers(id(first.trainerId()));
        store.lockRooms(id(first.roomId()));
        GroupClass current = schedules.groupClass(classId);
        if (!first.trainerId().equals(current.trainerId()) || !first.roomId().equals(current.roomId())) {
            throw conflict("ILLEGAL_TRANSITION", "Lịch lớp đã thay đổi. Vui lòng thử lại.");
        }
        return current;
    }

    private Booking lockBooking(boolean pt, long bookingId) {
        Booking initial = booking(pt, bookingId);
        store.lockMember(id(initial.memberId()));
        if (pt) {
            store.lockTrainers(id(initial.trainerId()));
            store.lockRooms(id(initial.roomId()));
        } else {
            lockClassResources(id(initial.classId()));
        }
        Booking current = booking(pt, bookingId);
        store.lockMembership(id(current.membershipId()));
        if (!pt) {
            store.lockClass(id(current.classId()));
        }
        String table = pt ? "pt_sessions" : "class_bookings";
        store.sql("SELECT id FROM " + table + " WHERE id = :id FOR UPDATE")
            .param("id", bookingId).query(Long.class).optional().orElseThrow(BookingRules::missing);
        return current;
    }

    private void lockActiveMember(PhaseActor actor, long member) {
        if (!ACTIVE_MEMBER.equals(store.lockMember(member))) {
            throw conflict("MEMBER_INACTIVE", "Hội viên đang ngừng hoạt động.");
        }
        if (!actor.isOperator() && !ownsMember(actor, member)) {
            throw missing();
        }
    }

    private boolean ownsMember(PhaseActor actor, long member) {
        return store.exists("SELECT 1 FROM members WHERE id = :member AND user_id = :user AND status = 'ACTIVE'",
            Map.of("member", member, "user", actor.userId()));
    }

    private long memberForWrite(PhaseActor actor, Long requested) {
        if (actor.isOperator()) {
            if (requested == null) {
                throw invalid("Vui lòng chọn hội viên.");
            }
            return requested;
        }
        return scopedId(requested, store.ownMember(actor));
    }

    private static long scopedId(Long requested, long expected) {
        if (requested != null && requested != expected) {
            throw missing();
        }
        return expected;
    }

    private PageResponse<Booking> listHistory(String inner, HistoryFilters filters, PageRequest page) {
        var args = new HashMap<String, Object>();
        var where = new StringBuilder(" WHERE 1 = 1");
        if (filters.memberId() != null) {
            args.put("member", filters.memberId());
            where.append(" AND member_id = :member");
        }
        if (filters.trainerId() != null) {
            args.put("trainer", filters.trainerId());
            where.append(" AND trainer_id = :trainer");
        }
        if (filters.status() != null) {
            args.put("status", filters.status());
            where.append(" AND status = :status");
        }
        BookingRules.addRange(where, args, "starts_at", "ends_at", filters.from(), filters.to());
        return store.page("SELECT *", "FROM (" + inner + ") bookings" + where, "starts_at DESC, type, id DESC",
            args, (row, n) -> readBooking(row), page);
    }

    private Booking booking(boolean pt, long bookingId) {
        return store.sql(pt ? PT_BOOKINGS + " WHERE p.id = :id" : CLASS_BOOKINGS + " WHERE b.id = :id")
            .param("id", bookingId).query((row, n) -> readBooking(row)).optional().orElseThrow(BookingRules::missing);
    }

    private static void requiresConfirmed(Booking booking) {
        if (!"CONFIRMED".equals(booking.status())) {
            throw conflict("ILLEGAL_TRANSITION", "Lịch không còn ở trạng thái giữ chỗ.");
        }
    }

    private static Booking readBooking(ResultSet row) throws SQLException {
        return new Booking(row.getString("id"), row.getString("member_id"), row.getString("member_name"),
            row.getString("trainer_id"), row.getString("trainer_name"), instant(row, "starts_at"), instant(row, "ends_at"),
            row.getString("status"), row.getString("class_id"), row.getString("room_id"), row.getString("membership_id"),
            row.getString("title"), row.getString("type"));
    }

    private record PtPricing(BigDecimal price, int sessions, BigDecimal rate) {}
}
