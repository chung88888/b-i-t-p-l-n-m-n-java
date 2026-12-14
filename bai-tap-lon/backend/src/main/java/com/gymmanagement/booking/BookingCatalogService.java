package com.gymmanagement.booking;

import static com.gymmanagement.booking.BookingRules.conflict;
import static com.gymmanagement.booking.BookingRules.invalid;
import static com.gymmanagement.booking.BookingRules.patch;
import static com.gymmanagement.booking.BookingRules.timestamp;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.gymmanagement.booking.BookingDtos.Assignment;
import com.gymmanagement.booking.BookingDtos.AssignmentWrite;
import com.gymmanagement.booking.BookingDtos.PageRequest;
import com.gymmanagement.booking.BookingDtos.Room;
import com.gymmanagement.booking.BookingDtos.RoomWrite;
import com.gymmanagement.booking.BookingDtos.Trainer;
import com.gymmanagement.booking.BookingDtos.TrainerWrite;
import com.gymmanagement.common.PageResponse;
import com.gymmanagement.common.PhaseActor;
import com.gymmanagement.common.SqlWrite;
import jakarta.validation.Validator;
import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class BookingCatalogService {
    private static final ZoneId CLUB_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final String TRAINER_FROM = """
        FROM trainers t LEFT JOIN trainer_compensation_settings p ON p.id = (
            SELECT s.id FROM trainer_compensation_settings s
            WHERE s.trainer_id = t.id AND s.effective_from <= :today
            ORDER BY s.effective_from DESC LIMIT 1
        )
        """;
    private static final String TRAINER_SELECT = "SELECT t.*, p.monthly_base_salary, p.pt_commission_rate";
    private static final String ASSIGNMENT_FROM =
        " FROM trainer_assignments a JOIN members m ON m.id = a.member_id WHERE a.trainer_id = :trainer";
    private static final String ASSIGNMENT_SELECT = "SELECT a.*, m.full_name AS member_name";

    private final BookingRepository store;
    private final ObjectMapper json;
    private final Validator validator;
    private final Clock clock;

    BookingCatalogService(BookingRepository store, ObjectMapper json, Validator validator, Clock clock) {
        this.store = store;
        this.json = json;
        this.validator = validator;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public PageResponse<Trainer> trainers(PhaseActor actor, String q, Boolean isActive, PageRequest page) {
        var args = new HashMap<String, Object>();
        args.put("today", today());
        String where = catalogFilter("t.", actor, q, isActive, "t.full_name", args);
        return store.page(TRAINER_SELECT, TRAINER_FROM + where, "t.full_name, t.id", args,
            (row, n) -> trainer(row, actor.managesClub()), page);
    }

    @Transactional(readOnly = true)
    public Trainer trainer(PhaseActor actor, long id) {
        return store.sql(TRAINER_SELECT + " " + TRAINER_FROM + " WHERE t.id = :id" +
                (actor.managesClub() ? "" : " AND t.status = 'ACTIVE'"))
            .param("today", today()).param("id", id).query((row, n) -> trainer(row, actor.managesClub()))
            .optional().orElseThrow(BookingRules::missing);
    }

    @Transactional
    public Trainer createTrainer(PhaseActor actor, TrainerWrite input) {
        verifyTrainerUser(input.userId());
        try {
            long id = SqlWrite.insert(store.sql("""
                INSERT INTO trainers (code, full_name, phone, email, specialties, years_experience, status, user_id)
                VALUES (:code, :name, :phone, :email, :specialties, :years, :status, :user)
                """).params(trainerParams(input)));
            writeCompensation(id, input);
            store.audit(actor, "TRAINER_CREATED", "TRAINER", id, null);
            return trainer(actor, id);
        } catch (DuplicateKeyException duplicate) {
            throw conflict("DUPLICATE_RESOURCE", "Mã huấn luyện viên hoặc tài khoản đã được sử dụng.");
        }
    }

    @Transactional
    public Trainer updateTrainer(PhaseActor actor, long id, ObjectNode updates) {
        store.lockTrainers(id);
        Trainer current = trainer(actor, id);
        TrainerWrite input = patch(new TrainerWrite(current.code(), current.fullName(), current.phone(), current.email(),
            current.specialties(), current.yearsExperience(), new BigDecimal(current.salaryVnd()), current.commissionRate(),
            current.isActive(), BookingRules.id(current.userId())), updates, TrainerWrite.class, json, validator);
        if (!Boolean.FALSE.equals(input.isActive())) {
            verifyTrainerUser(input.userId());
        }
        if (current.isActive() && Boolean.FALSE.equals(input.isActive())) {
            ensureNoFutureBookings("trainer_id", id);
        }
        try {
            Map<String, Object> args = trainerParams(input);
            args.put("id", id);
            store.sql("""
                UPDATE trainers SET code = :code, full_name = :name, phone = :phone, email = :email,
                    specialties = :specialties, years_experience = :years, status = :status, user_id = :user
                WHERE id = :id
                """).params(args).update();
            if (input.salaryVnd().compareTo(new BigDecimal(current.salaryVnd())) != 0
                || input.commissionRate().compareTo(current.commissionRate()) != 0) {
                writeCompensation(id, input);
            }
            store.audit(actor, "TRAINER_UPDATED", "TRAINER", id, null);
            return trainer(actor, id);
        } catch (DuplicateKeyException duplicate) {
            throw conflict("DUPLICATE_RESOURCE", "Mã huấn luyện viên hoặc tài khoản đã được sử dụng.");
        }
    }

    @Transactional
    public void deactivateTrainer(PhaseActor actor, long id) {
        store.lockTrainers(id);
        ensureNoFutureBookings("trainer_id", id);
        store.sql("UPDATE trainers SET status = 'INACTIVE' WHERE id = :id").param("id", id).update();
        store.audit(actor, "TRAINER_DEACTIVATED", "TRAINER", id, null);
    }

    @Transactional(readOnly = true)
    public PageResponse<Room> rooms(PhaseActor actor, String q, Boolean isActive, PageRequest page) {
        var args = new HashMap<String, Object>();
        String where = catalogFilter("", actor, q, isActive, "name", args);
        return store.page("SELECT *", "FROM rooms" + where, "name, id", args, (row, n) -> room(row), page);
    }

    @Transactional(readOnly = true)
    public Room room(PhaseActor actor, long id) {
        return store.sql("SELECT * FROM rooms WHERE id = :id" + (actor.managesClub() ? "" : " AND status = 'ACTIVE'"))
            .param("id", id).query((row, n) -> room(row)).optional().orElseThrow(BookingRules::missing);
    }

    @Transactional
    public Room createRoom(PhaseActor actor, RoomWrite input) {
        try {
            long id = SqlWrite.insert(store.sql("""
                INSERT INTO rooms (code, name, capacity, status)
                VALUES (:code, :name, :capacity, :status)
                """).params(roomParams(input)));
            store.audit(actor, "ROOM_CREATED", "ROOM", id, null);
            return room(actor, id);
        } catch (DuplicateKeyException duplicate) {
            throw conflict("DUPLICATE_RESOURCE", "Mã phòng tập đã được sử dụng.");
        }
    }

    @Transactional
    public Room updateRoom(PhaseActor actor, long id, ObjectNode updates) {
        store.lockRooms(id);
        Room current = room(actor, id);
        RoomWrite input = patch(new RoomWrite(current.code(), current.name(), current.capacity(), current.isActive()),
            updates, RoomWrite.class, json, validator);
        if (current.isActive() && Boolean.FALSE.equals(input.isActive())) {
            ensureNoFutureBookings("room_id", id);
        }
        if (store.exists("""
            SELECT 1 FROM classes WHERE room_id = :id AND status = 'SCHEDULED'
                AND ends_at > :now AND capacity > :capacity
            """, Map.of("id", id, "now", timestamp(clock.instant()), "capacity", input.capacity()))) {
            throw conflict("CAPACITY_EXCEEDED", "Sức chứa mới nhỏ hơn một lớp đã lên lịch.");
        }
        try {
            Map<String, Object> args = roomParams(input);
            args.put("id", id);
            store.sql("UPDATE rooms SET code = :code, name = :name, capacity = :capacity, status = :status WHERE id = :id")
                .params(args).update();
            store.audit(actor, "ROOM_UPDATED", "ROOM", id, null);
            return room(actor, id);
        } catch (DuplicateKeyException duplicate) {
            throw conflict("DUPLICATE_RESOURCE", "Mã phòng tập đã được sử dụng.");
        }
    }

    @Transactional
    public void deactivateRoom(PhaseActor actor, long id) {
        store.lockRooms(id);
        ensureNoFutureBookings("room_id", id);
        store.sql("UPDATE rooms SET status = 'INACTIVE' WHERE id = :id").param("id", id).update();
        store.audit(actor, "ROOM_DEACTIVATED", "ROOM", id, null);
    }

    @Transactional(readOnly = true)
    public PageResponse<Assignment> assignments(PhaseActor actor, long trainerId, PageRequest page) {
        store.trainerScope(actor, trainerId);
        if (!store.exists("SELECT 1 FROM trainers WHERE id = :trainer", Map.of("trainer", trainerId))) {
            throw BookingRules.missing();
        }
        return store.page(ASSIGNMENT_SELECT, ASSIGNMENT_FROM, "a.starts_on DESC, a.id DESC",
            Map.of("trainer", trainerId), (row, n) -> assignment(row), page);
    }

    @Transactional
    public Assignment createAssignment(PhaseActor actor, long trainerId, AssignmentWrite input) {
        requireActiveAssignmentMember(store.lockMember(input.memberId()));
        store.lockTrainers(trainerId);
        verifyAssignment(trainerId, input, 0);
        long id = SqlWrite.insert(store.sql("""
            INSERT INTO trainer_assignments (trainer_id, member_id, starts_on, ends_on)
            VALUES (:trainer, :member, :startOn, :endOn)
            """).param("trainer", trainerId).param("member", input.memberId())
            .param("startOn", input.startsOn()).param("endOn", input.endsOn(), Types.DATE));
        store.audit(actor, "TRAINER_ASSIGNMENT_CREATED", "TRAINER_ASSIGNMENT", id, null);
        return assignment(trainerId, id);
    }

    @Transactional
    public Assignment updateAssignment(PhaseActor actor, long trainerId, long id, ObjectNode updates) {
        Assignment current = assignment(trainerId, id);
        AssignmentWrite input = patch(new AssignmentWrite(BookingRules.id(current.memberId()), current.startsOn(),
            current.endsOn()), updates, AssignmentWrite.class, json, validator);
        long oldMember = BookingRules.id(current.memberId());
        String firstStatus = store.lockMember(Math.min(oldMember, input.memberId()));
        if (oldMember != input.memberId()) {
            String secondStatus = store.lockMember(Math.max(oldMember, input.memberId()));
            requireActiveAssignmentMember(oldMember < input.memberId() ? secondStatus : firstStatus);
        }
        store.lockTrainers(trainerId);
        if (!current.equals(assignment(trainerId, id))) {
            throw conflict("ILLEGAL_TRANSITION", "Phân công đã thay đổi. Vui lòng tải lại dữ liệu.");
        }
        verifyAssignment(trainerId, input, id);
        store.sql("""
            UPDATE trainer_assignments SET member_id = :member, starts_on = :startOn, ends_on = :endOn
            WHERE id = :id AND trainer_id = :trainer
            """).param("member", input.memberId()).param("startOn", input.startsOn())
            .param("endOn", input.endsOn(), Types.DATE).param("id", id).param("trainer", trainerId).update();
        store.audit(actor, "TRAINER_ASSIGNMENT_UPDATED", "TRAINER_ASSIGNMENT", id, null);
        return assignment(trainerId, id);
    }

    private void verifyAssignment(long trainerId, AssignmentWrite input, long exclude) {
        store.requireTrainerActive(trainerId);
        if (input.endsOn() != null && input.endsOn().isBefore(input.startsOn())) {
            throw invalid("Ngày kết thúc không thể trước ngày bắt đầu.");
        }
        if (store.exists("""
            SELECT 1 FROM trainer_assignments WHERE trainer_id = :trainer AND member_id = :member AND id <> :exclude
                AND starts_on <= :endOn AND (ends_on IS NULL OR ends_on >= :startOn)
            """, Map.of("trainer", trainerId, "member", input.memberId(), "exclude", exclude, "startOn", input.startsOn(),
            "endOn", input.endsOn() == null ? LocalDate.of(9999, 12, 31) : input.endsOn()))) {
            throw conflict("SLOT_CONFLICT", "Hội viên đã được huấn luyện viên này phụ trách trong kỳ.");
        }
    }

    private static void requireActiveAssignmentMember(String status) {
        if (!"ACTIVE".equals(status)) {
            throw conflict("MEMBER_INACTIVE", "Chỉ có thể phân công hội viên đang hoạt động.");
        }
    }

    private Assignment assignment(long trainer, long id) {
        return store.sql(ASSIGNMENT_SELECT + ASSIGNMENT_FROM + " AND a.id = :id")
            .param("trainer", trainer).param("id", id).query((row, n) -> assignment(row))
            .optional().orElseThrow(BookingRules::missing);
    }

    private void verifyTrainerUser(Long id) {
        if (id != null && !store.exists("""
            SELECT 1 FROM users u JOIN user_roles ur ON ur.user_id = u.id JOIN roles r ON r.id = ur.role_id
            WHERE u.id = :id AND u.status = 'ACTIVE' AND r.code = 'TRAINER'
            """, Map.of("id", id))) {
            throw invalid("Tài khoản liên kết phải đang hoạt động và có vai trò huấn luyện viên.");
        }
    }

    private void writeCompensation(long trainer, TrainerWrite input) {
        var rate = input.commissionRate();
        if (rate.stripTrailingZeros().scale() > 2) {
            throw invalid("Tỷ lệ hoa hồng chỉ hỗ trợ tối đa hai chữ số thập phân.");
        }
        var args = Map.of("trainer", trainer, "date", today(), "salary", BookingRules.exactMoney(input.salaryVnd()), "rate", rate);
        int updated = store.sql("""
            UPDATE trainer_compensation_settings SET monthly_base_salary = :salary, pt_commission_rate = :rate
            WHERE trainer_id = :trainer AND effective_from = :date
            """).params(args).update();
        if (updated == 0 && !store.exists("""
            SELECT 1 FROM trainer_compensation_settings WHERE trainer_id = :trainer AND effective_from = :date
            """, Map.of("trainer", trainer, "date", args.get("date")))) {
            store.sql("""
                INSERT INTO trainer_compensation_settings (trainer_id, effective_from, monthly_base_salary, pt_commission_rate)
                VALUES (:trainer, :date, :salary, :rate)
                """).params(args).update();
        }
    }

    private void ensureNoFutureBookings(String column, long id) {
        var args = Map.of("id", id, "now", timestamp(clock.instant()));
        if (store.exists("SELECT 1 FROM classes WHERE " + column +
                " = :id AND status = 'SCHEDULED' AND ends_at > :now", args)
            || store.exists("SELECT 1 FROM pt_sessions WHERE " + column +
                " = :id AND status = 'CONFIRMED' AND ends_at > :now", args)) {
            throw conflict("DEPENDENT_RECORDS", "Còn lịch tập sắp diễn ra. Hãy xử lý lịch trước khi ngừng hoạt động.");
        }
    }

    private Map<String, Object> trainerParams(TrainerWrite input) {
        Map<String, Object> args = new HashMap<>();
        args.put("code", input.code().strip());
        args.put("name", input.fullName().strip());
        args.put("phone", input.phone());
        args.put("email", input.email());
        args.put("specialties", encode(input.specialties()));
        args.put("years", input.yearsExperience());
        args.put("status", status(input.isActive()));
        args.put("user", input.userId());
        return args;
    }

    private static Map<String, Object> roomParams(RoomWrite input) {
        return new HashMap<>(Map.of("code", input.code().strip(), "name", input.name().strip(),
            "capacity", input.capacity(), "status", status(input.isActive())));
    }

    private static String status(Boolean active) {
        return Boolean.FALSE.equals(active) ? "INACTIVE" : "ACTIVE";
    }

    private String encode(List<String> specialties) {
        try {
            return json.writeValueAsString(specialties);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Could not serialize trainer specialties", exception);
        }
    }

    private Trainer trainer(ResultSet row, boolean privateFields) throws SQLException {
        try {
            List<String> specialties = json.readValue(row.getString("specialties"), new TypeReference<>() {});
            BigDecimal salary = row.getBigDecimal("monthly_base_salary");
            BigDecimal rate = row.getBigDecimal("pt_commission_rate");
            return new Trainer(row.getString("id"), row.getString("code"), row.getString("full_name"),
                privateFields ? row.getString("phone") : null, privateFields ? row.getString("email") : null,
                specialties, row.getInt("years_experience"), privateFields ? (salary == null ? "0" : salary.toPlainString()) : null,
                privateFields ? (rate == null ? BigDecimal.ZERO : rate) : null, "ACTIVE".equals(row.getString("status")),
                privateFields ? row.getString("user_id") : null);
        } catch (JsonProcessingException exception) {
            throw new SQLException("Could not decode trainer specialties", exception);
        }
    }

    private static Room room(ResultSet row) throws SQLException {
        return new Room(row.getString("id"), row.getString("code"), row.getString("name"), row.getInt("capacity"),
            "ACTIVE".equals(row.getString("status")));
    }

    private static Assignment assignment(ResultSet row) throws SQLException {
        return new Assignment(row.getString("id"), row.getString("trainer_id"), row.getString("member_id"),
            row.getString("member_name"), row.getObject("starts_on", LocalDate.class), row.getObject("ends_on", LocalDate.class));
    }

    private static String catalogFilter(String prefix, PhaseActor actor, String q, Boolean active,
                                        String name, Map<String, Object> args) {
        String result = " WHERE 1 = 1";
        if (!actor.managesClub() || active != null) {
            args.put("filterStatus", !actor.managesClub() ? "ACTIVE" : status(active));
            result += " AND " + prefix + "status = :filterStatus";
        }
        if (q != null && !q.isBlank()) {
            args.put("q", q.strip());
            result += " AND (LOCATE(:q, " + name + ") > 0 OR LOCATE(:q, " + prefix + "code) > 0)";
        }
        return result;
    }

    private LocalDate today() {
        return LocalDate.now(clock.withZone(CLUB_ZONE));
    }
}
