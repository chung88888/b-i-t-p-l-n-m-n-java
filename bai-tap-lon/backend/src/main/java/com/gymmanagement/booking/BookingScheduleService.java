package com.gymmanagement.booking;

import static com.gymmanagement.booking.BookingRepository.instant;
import static com.gymmanagement.booking.BookingRules.conflict;
import static com.gymmanagement.booking.BookingRules.future;
import static com.gymmanagement.booking.BookingRules.interval;
import static com.gymmanagement.booking.BookingRules.invalid;
import static com.gymmanagement.booking.BookingRules.patch;
import static com.gymmanagement.booking.BookingRules.timestamp;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.gymmanagement.booking.BookingDtos.ClassType;
import com.gymmanagement.booking.BookingDtos.ClassWrite;
import com.gymmanagement.booking.BookingDtos.GroupClass;
import com.gymmanagement.booking.BookingDtos.PageRequest;
import com.gymmanagement.booking.BookingDtos.Schedule;
import com.gymmanagement.booking.BookingDtos.ScheduleWrite;
import com.gymmanagement.common.PageResponse;
import com.gymmanagement.common.PhaseActor;
import com.gymmanagement.common.SqlWrite;
import com.gymmanagement.membership.ClubHours;
import com.gymmanagement.settings.ClubSettings;
import jakarta.validation.Validator;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
class BookingScheduleService {
    private static final String CLASS_FROM = """
        FROM classes c JOIN trainers t ON t.id = c.trainer_id JOIN rooms r ON r.id = c.room_id
        """;
    private static final String CLASS_SELECT = """
        SELECT c.*, t.full_name AS trainer_name, r.name AS room_name, (
            SELECT COUNT(*) FROM class_bookings b
            WHERE b.class_id = c.id AND b.status IN ('CONFIRMED', 'ATTENDED', 'NO_SHOW')
        ) AS booked_count
        """;
    private static final String ACTIVE_SHIFTS = """
        FROM trainer_schedules WHERE trainer_id = :trainer AND status = 'ACTIVE'
        """;

    private final BookingRepository store;
    private final ObjectMapper json;
    private final Validator validator;
    private final Clock clock;
    private final ClubSettings club;

    BookingScheduleService(BookingRepository store, ObjectMapper json, Validator validator, Clock clock,
                           ClubSettings club) {
        this.store = store;
        this.json = json;
        this.validator = validator;
        this.clock = clock;
        this.club = club;
    }

    @Transactional(readOnly = true)
    public PageResponse<GroupClass> classes(PhaseActor actor, ClassType type, Long trainer, Long room, Instant from,
                                            Instant to, PageRequest page) {
        var args = new HashMap<String, Object>();
        var conditions = new StringBuilder(" WHERE 1 = 1");
        if (actor.has("ROLE_TRAINER") && !actor.isOperator() && !actor.has("ROLE_MEMBER")) {
            long ownTrainer = store.ownTrainer(actor);
            if (trainer != null && trainer != ownTrainer) {
                throw BookingRules.missing();
            }
            trainer = ownTrainer;
        }
        if (!actor.isOperator()) {
            conditions.append(" AND c.status <> 'CANCELLED'");
        }
        if (type != null) {
            args.put("type", type.name());
            conditions.append(" AND c.class_type = :type");
        }
        if (trainer != null) {
            args.put("trainer", trainer);
            conditions.append(" AND c.trainer_id = :trainer");
        }
        if (room != null) {
            args.put("room", room);
            conditions.append(" AND c.room_id = :room");
        }
        BookingRules.addRange(conditions, args, "c.starts_at", "c.ends_at", from, to);
        return store.page(CLASS_SELECT, CLASS_FROM + conditions, "c.starts_at, c.id", args,
            (row, index) -> readClass(row), page);
    }

    @Transactional(readOnly = true)
    public GroupClass viewClass(PhaseActor actor, long id) {
        GroupClass group = groupClass(id);
        if (!actor.isOperator() && "CANCELLED".equals(group.status())) {
            throw BookingRules.missing();
        }
        if (actor.has("ROLE_TRAINER") && !actor.isOperator() && !actor.has("ROLE_MEMBER")) {
            store.trainerScope(actor, BookingRules.id(group.trainerId()));
        }
        return group;
    }

    GroupClass groupClass(long id) {
        return store.sql(CLASS_SELECT + CLASS_FROM + " WHERE c.id = :id").param("id", id)
            .query((row, n) -> readClass(row)).optional().orElseThrow(BookingRules::missing);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public GroupClass createClass(PhaseActor actor, ClassWrite input) {
        store.lockTrainers(input.trainerId());
        store.lockRooms(input.roomId());
        verifyClass(input, null);
        long id = SqlWrite.insert(store.sql("""
            INSERT INTO classes (name, class_type, trainer_id, room_id, starts_at, ends_at, capacity)
            VALUES (:title, :type, :trainer, :room, :startAt, :endAt, :capacity)
            """).params(classParams(input)));
        store.audit(actor, "CLASS_CREATED", "CLASS", id, null);
        return groupClass(id);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public GroupClass updateClass(PhaseActor actor, long id, ObjectNode updates) {
        GroupClass before = groupClass(id);
        ClassWrite input = patch(classWrite(before), updates, ClassWrite.class, json, validator);
        store.lockTrainers(BookingRules.id(before.trainerId()), input.trainerId());
        store.lockRooms(BookingRules.id(before.roomId()), input.roomId());
        store.lockClass(id);
        GroupClass current = groupClass(id);
        if (!classWrite(before).equals(classWrite(current))) {
            throw conflict("ILLEGAL_TRANSITION", "Lịch lớp đã thay đổi. Vui lòng tải lại dữ liệu.");
        }
        requiresScheduled(current);
        future(current.startAt(), clock.instant());
        boolean changedSchedule = !current.trainerId().equals(input.trainerId().toString())
            || !current.roomId().equals(input.roomId().toString()) || !current.type().equals(input.type().name())
            || !current.startAt().equals(input.startAt()) || !current.endAt().equals(input.endAt());
        if (changedSchedule && store.sql("SELECT EXISTS(SELECT 1 FROM class_bookings WHERE class_id=:id)")
                .param("id", id).query(Boolean.class).single()) {
            throw conflict("DEPENDENT_RECORDS", "Lớp có lịch sử đăng ký. Hãy tạo lớp mới nếu cần đổi lịch.");
        }
        if (current.bookedCount() > input.capacity()) {
            throw conflict("CAPACITY_EXCEEDED", "Sức chứa mới nhỏ hơn số chỗ đã giữ.");
        }
        verifyClass(input, id);
        Map<String, Object> args = new HashMap<>(classParams(input));
        args.put("id", id);
        store.sql("""
            UPDATE classes SET name = :title, class_type = :type, trainer_id = :trainer, room_id = :room,
                starts_at = :startAt, ends_at = :endAt, capacity = :capacity
            WHERE id = :id
            """).params(args).update();
        store.audit(actor, "CLASS_UPDATED", "CLASS", id, null);
        return groupClass(id);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void deleteClass(PhaseActor actor, long id) {
        GroupClass before = groupClass(id);
        store.lockTrainers(BookingRules.id(before.trainerId()));
        store.lockRooms(BookingRules.id(before.roomId()));
        store.lockClass(id);
        GroupClass current = groupClass(id);
        if (!before.trainerId().equals(current.trainerId()) || !before.roomId().equals(current.roomId())) {
            throw conflict("ILLEGAL_TRANSITION", "Lịch lớp đã thay đổi. Vui lòng tải lại dữ liệu.");
        }
        if ("CANCELLED".equals(current.status())) {
            return;
        }
        requiresScheduled(current);
        future(current.startAt(), clock.instant());
        if (current.bookedCount() > 0) {
            throw conflict("DEPENDENT_RECORDS", "Cần hủy các lịch giữ chỗ trước khi xóa lớp.");
        }
        var args = Map.of("id", id);
        if (store.exists("SELECT 1 FROM class_bookings WHERE class_id = :id", args)) {
            store.sql("UPDATE classes SET status = 'CANCELLED' WHERE id = :id").params(args).update();
        } else {
            store.sql("DELETE FROM classes WHERE id = :id").params(args).update();
        }
        store.audit(actor, "CLASS_CANCELLED", "CLASS", id, null);
    }

    @Transactional(readOnly = true)
    public PageResponse<Schedule> shifts(PhaseActor actor, long trainer, Instant from, Instant to, PageRequest page) {
        store.trainerScope(actor, trainer);
        trainerExists(trainer);
        var args = new HashMap<String, Object>();
        args.put("trainer", trainer);
        var conditions = new StringBuilder();
        BookingRules.addRange(conditions, args, "starts_at", "ends_at", from, to);
        return store.page("SELECT *", ACTIVE_SHIFTS + conditions, "starts_at, id", args,
            (row, n) -> schedule(row), page);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Schedule createShift(PhaseActor actor, long trainer, ScheduleWrite input) {
        store.lockTrainers(trainer);
        store.trainerScope(actor, trainer);
        store.requireTrainerActive(trainer);
        verifyShift(trainer, input, 0);
        var id = SqlWrite.insert(store.sql("""
            INSERT INTO trainer_schedules (trainer_id, starts_at, ends_at)
            VALUES (:trainer, :startAt, :endAt)
            """).params(shiftArgs(trainer, input)));
        store.audit(actor, "TRAINER_SHIFT_CREATED", "TRAINER_SCHEDULE", id, null);
        return shift(trainer, id);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Schedule updateShift(PhaseActor actor, long trainer, long id, ObjectNode updates) {
        store.lockTrainers(trainer);
        store.trainerScope(actor, trainer);
        store.requireTrainerActive(trainer);
        Schedule before = shift(trainer, id);
        var input = patch(new ScheduleWrite(before.startAt(), before.endAt()), updates, ScheduleWrite.class, json, validator);
        verifyShift(trainer, input, id);
        preserveShiftCoverage(trainer, before, input);
        var args = shiftArgs(trainer, input);
        args.put("id", id);
        store.sql("""
            UPDATE trainer_schedules SET starts_at = :startAt, ends_at = :endAt
            WHERE trainer_id = :trainer AND id = :id AND status = 'ACTIVE'
            """).params(args).update();
        store.audit(actor, "TRAINER_SHIFT_UPDATED", "TRAINER_SCHEDULE", id, null);
        return shift(trainer, id);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void cancelShift(PhaseActor actor, long trainer, long id) {
        store.lockTrainers(trainer);
        store.trainerScope(actor, trainer);
        Schedule before = shift(trainer, id);
        preserveShiftCoverage(trainer, before, null);
        store.sql("""
            UPDATE trainer_schedules SET status = 'CANCELLED'
            WHERE trainer_id = :trainer AND id = :id AND status = 'ACTIVE'
            """).param("trainer", trainer).param("id", id).update();
        store.audit(actor, "TRAINER_SHIFT_CANCELLED", "TRAINER_SCHEDULE", id, null);
    }

    @Transactional(readOnly = true)
    public List<BookingTime> availability(long trainer, Instant from, Instant to, int durationMinutes) {
        interval(from, to);
        if (durationMinutes < 1 || durationMinutes > 720 || Duration.between(from, to).compareTo(Duration.ofDays(31)) > 0) {
            throw invalid("Khoảng tra cứu tối đa 31 ngày và thời lượng từ 1 đến 720 phút.");
        }
        trainerExists(trainer);
        store.requireTrainerActive(trainer);
        Instant now = clock.instant();
        if (!to.isAfter(now)) {
            return List.of();
        }
        Instant start = from.isAfter(now) ? from : now.truncatedTo(java.time.temporal.ChronoUnit.SECONDS).plusSeconds(1);
        if (!start.isBefore(to)) {
            return List.of();
        }
        var args = shiftArgs(trainer, new ScheduleWrite(start, to));
        var shifts = store.sql("SELECT starts_at, ends_at " + ACTIVE_SHIFTS
                + " AND starts_at < :endAt AND ends_at > :startAt ORDER BY starts_at")
            .params(args).query((row, n) -> new BookingTime(instant(row, "starts_at"), instant(row, "ends_at"))).list();
        var requested = new BookingTime(start, to);
        var unavailable = new ArrayList<>(store.busy(trainer, start, to));
        unavailable.addAll(clubClosures(requested, club.hours()));
        return BookingTime.available(shifts, unavailable, requested,
            Duration.ofMinutes(durationMinutes));
    }

    private static List<BookingTime> clubClosures(BookingTime requested, List<ClubHours.Window> hours) {
        LocalDate first = requested.startAt().atZone(ClubHours.ZONE).toLocalDate();
        LocalDate last = requested.endAt().minusNanos(1).atZone(ClubHours.ZONE).toLocalDate();
        var openings = new ArrayList<BookingTime>();
        for (LocalDate day = first; !day.isAfter(last); day = day.plusDays(1)) {
            Instant midnight = day.atStartOfDay(ClubHours.ZONE).toInstant();
            int weekday = day.getDayOfWeek().getValue();
            for (ClubHours.Window window : hours) {
                if (window.weekday() == weekday) {
                    openings.add(new BookingTime(midnight.plus(Duration.ofMinutes(ClubHours.parseMinute(window.opensAt()))),
                        midnight.plus(Duration.ofMinutes(ClubHours.parseMinute(window.closesAt())))));
                }
            }
        }
        return BookingTime.available(List.of(requested), openings, requested, Duration.ofNanos(1));
    }

    static void requiresScheduled(GroupClass group) {
        if (!"SCHEDULED".equals(group.status())) {
            throw conflict("ILLEGAL_TRANSITION", "Lớp không còn ở trạng thái đã lên lịch.");
        }
    }

    private void verifyClass(ClassWrite input, Long exclude) {
        interval(input.startAt(), input.endAt());
        future(input.startAt(), clock.instant());
        store.requireTrainerActive(input.trainerId());
        if (store.roomCapacity(input.roomId()) < input.capacity()) {
            throw conflict("CAPACITY_EXCEEDED", "Sức chứa lớp vượt sức chứa phòng tập.");
        }
        store.requireShift(input.trainerId(), input.startAt(), input.endAt());
        store.requireResourcesFree(input.trainerId(), input.roomId(), input.startAt(), input.endAt(), exclude);
    }

    private void verifyShift(long trainer, ScheduleWrite input, long exceptId) {
        interval(input.startAt(), input.endAt());
        future(input.startAt(), clock.instant());
        var args = shiftArgs(trainer, input);
        args.put("exceptId", exceptId);
        if (store.exists("SELECT 1 " + ACTIVE_SHIFTS +
                " AND id <> :exceptId AND starts_at < :endAt AND ends_at > :startAt", args)) {
            throw conflict("SLOT_CONFLICT", "Ca làm mới trùng với một ca làm đã có.");
        }
    }

    private void preserveShiftCoverage(long trainer, Schedule previous, ScheduleWrite replacement) {
        var busyPeriods = store.busy(trainer, previous.startAt(), previous.endAt());
        for (BookingTime busy : busyPeriods) {
            if (busy.endAt().isAfter(clock.instant())
                && !busy.startAt().isBefore(previous.startAt()) && !busy.endAt().isAfter(previous.endAt())
                && (replacement == null || busy.startAt().isBefore(replacement.startAt())
                    || busy.endAt().isAfter(replacement.endAt()))) {
                throw conflict("DEPENDENT_RECORDS", "Ca làm đang bao phủ lịch tập đã tạo.");
            }
        }
    }

    private Schedule shift(long trainer, long id) {
        return store.sql("SELECT * " + ACTIVE_SHIFTS + " AND id = :id").param("trainer", trainer).param("id", id)
            .query((row, n) -> schedule(row)).optional().orElseThrow(BookingRules::missing);
    }

    private void trainerExists(long trainer) {
        if (!store.exists("SELECT 1 FROM trainers WHERE id = :trainer", Map.of("trainer", trainer))) {
            throw BookingRules.missing();
        }
    }

    private static Map<String, Object> classParams(ClassWrite input) {
        return Map.of("title", input.title().strip(), "type", input.type().name(), "trainer", input.trainerId(),
            "room", input.roomId(), "startAt", timestamp(input.startAt()), "endAt", timestamp(input.endAt()),
            "capacity", input.capacity());
    }

    private static ClassWrite classWrite(GroupClass group) {
        return new ClassWrite(group.title(), ClassType.valueOf(group.type()), BookingRules.id(group.trainerId()),
            BookingRules.id(group.roomId()), group.startAt(), group.endAt(), group.capacity());
    }

    private static Map<String, Object> shiftArgs(long trainer, ScheduleWrite input) {
        var args = new HashMap<String, Object>();
        args.put("trainer", trainer);
        BookingRepository.argumentsForInterval(args, input.startAt(), input.endAt());
        return args;
    }

    private static GroupClass readClass(ResultSet row) throws SQLException {
        return new GroupClass(row.getString("id"), row.getString("name"), row.getString("class_type"),
            row.getString("trainer_id"), row.getString("trainer_name"), row.getString("room_id"), row.getString("room_name"),
            instant(row, "starts_at"), instant(row, "ends_at"), row.getInt("capacity"), row.getLong("booked_count"),
            row.getString("status"));
    }

    private static Schedule schedule(ResultSet row) throws SQLException {
        return new Schedule(row.getString("id"), row.getString("trainer_id"), instant(row, "starts_at"), instant(row, "ends_at"),
            row.getString("status"));
    }
}
