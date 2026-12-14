package com.gymmanagement.equipment;

import static com.gymmanagement.common.SqlWrite.insert;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.gymmanagement.common.ApiException;
import com.gymmanagement.common.PageResponse;
import com.gymmanagement.equipment.EquipmentDtos.*;
import com.gymmanagement.membership.ClubHours;
import jakarta.validation.Validator;
import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Set;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class EquipmentService {

    private static final String ITEMS = "SELECT e.*,r.name room_name FROM equipment e LEFT JOIN rooms r ON e.room_id=r.id ";
    private static final Set<String> EDITABLE = Set.of("code","name","type","purchasedOn","costVnd","status",
            "nextMaintenanceOn","roomId");

    private final JdbcClient db;
    private final Clock clock;
    private final ObjectMapper json;
    private final Validator validator;

    EquipmentService(JdbcClient db, Clock clock, ObjectMapper json, Validator validator) {
        this.db = db;
        this.clock = clock;
        this.json = json;
        this.validator = validator;
    }

    PageResponse<Item> list(String q, String type, Status status, LocalDate dueBefore, int page, int size) {
        int offset = PageResponse.offset(page, size);
        String where = """
                WHERE (:q IS NULL OR LOCATE(:q,e.code)>0 OR LOCATE(:q,e.name)>0)
                  AND (:type IS NULL OR e.equipment_type=:type)
                  AND (:status IS NULL AND e.status<>'RETIRED' OR e.status=:status)
                  AND (:due IS NULL OR (e.next_maintenance_on<=:due AND e.status<>'RETIRED'))
                """;
        long total = equipmentFilters(db.sql("SELECT COUNT(*) FROM equipment e " + where), q, type, status, dueBefore)
                .query(Long.class).single();
        var items = equipmentFilters(db.sql(ITEMS + where + " ORDER BY e.name,e.id LIMIT :size OFFSET :offset"),
                q, type, status, dueBefore).param("size", size).param("offset", offset).query(this::map).list();
        return PageResponse.of(items, page, size, total);
    }

    Item find(long id) {
        return db.sql(ITEMS + "WHERE e.id=:id").param("id", id).query(this::map).optional()
                .orElseThrow(EquipmentService::notFound);
    }

    @Transactional
    public Item create(Write input, long actor) {
        validate(input);
        if (input.status() != null && input.status() != Status.AVAILABLE) {
            throw transition("Thiết bị mới bắt đầu ở trạng thái sẵn sàng.");
        }
        try {
            long id = insert(bind(db.sql("""
                    INSERT INTO equipment(code,name,equipment_type,purchased_on,purchase_price,status,next_maintenance_on,room_id)
                    VALUES (:code,:name,:type,:purchased,:cost,'AVAILABLE',:next,:room)
                    """), input));
            audit(actor, id, "EQUIPMENT_CREATED");
            return find(id);
        } catch (DuplicateKeyException duplicate) {
            throw duplicate();
        }
    }

    @Transactional
    public Item update(long id, ObjectNode patch, long actor) {
        Item item = lock(id);
        if (item.status() == Status.RETIRED) {
            throw transition("Thiết bị đã ngừng sử dụng.");
        }
        ObjectNode previous = json.valueToTree(new Write(item.code(), item.name(), item.type(), item.purchasedOn(),
                item.costVnd(), item.status(), item.nextMaintenanceOn(), item.roomId() == null ? null : Long.valueOf(item.roomId())));
        patch.fields().forEachRemaining(field -> {
            if (!EDITABLE.contains(field.getKey())) {
                throw invalid("Trường thiết bị không được hỗ trợ.");
            }
            previous.set(field.getKey(), field.getValue());
        });
        Write input;
        try {
            input = json.treeToValue(previous, Write.class);
        } catch (JsonProcessingException malformed) {
            throw invalid("Thông tin thiết bị không hợp lệ.");
        }
        validate(input);
        if (input.status() != item.status()) {
            throw transition("Dùng thao tác báo hỏng, bảo trì hoặc ngừng sử dụng để đổi trạng thái.");
        }
        try {
            bind(db.sql("""
                    UPDATE equipment SET code=:code,name=:name,equipment_type=:type,purchased_on=:purchased,
                        purchase_price=:cost,next_maintenance_on=:next,room_id=:room WHERE id=:id
                    """), input).param("id", id).update();
            audit(actor, id, "EQUIPMENT_UPDATED");
            return find(id);
        } catch (DuplicateKeyException duplicate) {
            throw duplicate();
        }
    }

    @Transactional
    public void remove(long id, long actor) {
        lock(id);
        if (hasOpenWork(id)) {
            throw transition("Hoàn thành bảo trì đang mở trước khi ngừng thiết bị.");
        }
        boolean history = db.sql("SELECT EXISTS(SELECT 1 FROM maintenance_records WHERE equipment_id=:id)")
                .param("id", id).query(Boolean.class).single();
        if (history) {
            db.sql("UPDATE equipment SET status='RETIRED' WHERE id=:id").param("id", id).update();
        } else {
            db.sql("DELETE FROM equipment WHERE id=:id").param("id", id).update();
        }
        audit(actor, id, "EQUIPMENT_REMOVED");
    }

    PageResponse<Work> history(long id, int page, int size) {
        int offset = PageResponse.offset(page, size);
        find(id);
        long total = db.sql("SELECT COUNT(*) FROM maintenance_records WHERE equipment_id=:id")
                .param("id", id).query(Long.class).single();
        var list = db.sql("""
                SELECT * FROM maintenance_records WHERE equipment_id=:id
                ORDER BY scheduled_at DESC,id DESC LIMIT :size OFFSET :offset
                """).param("id", id).param("size", size).param("offset", offset).query(this::mapWork).list();
        return PageResponse.of(list, page, size, total);
    }

    @Transactional
    public Work fault(long id, FaultWrite input, long actor) {
        Item item = lock(id);
        Instant stamp = input.reportedAt() == null ? clock.instant() : input.reportedAt();
        if (stamp.isAfter(clock.instant())) {
            throw invalid("Thời điểm hỏng không được nằm trong tương lai.");
        }
        if (item.status() == Status.RETIRED) {
            throw transition("Thiết bị đã ngừng sử dụng.");
        }
        long work = insert(db.sql("""
                INSERT INTO maintenance_records(equipment_id,created_by_user_id,type,status,scheduled_at,description)
                VALUES (:id,:actor,'FAULT','REPORTED',:at,:description)
                """).param("id", id).param("actor", actor).param("at", Timestamp.from(stamp))
                .param("description", input.description().strip()));
        if (item.status() != Status.IN_MAINTENANCE) {
            setStatus(id, Status.BROKEN);
        }
        audit(actor, id, "EQUIPMENT_FAULT_REPORTED");
        return work(work);
    }

    @Transactional
    public Work schedule(long id, ScheduleWrite input, long actor) {
        Item item = lock(id);
        if (input.scheduledAt() == null || input.scheduledAt().isBefore(clock.instant().minusSeconds(300))) {
            throw invalid("Chọn thời điểm bảo trì hiện tại hoặc trong tương lai.");
        }
        if (item.status() == Status.RETIRED || hasOpenWork(id)) {
            throw transition("Thiết bị đã ngừng sử dụng hoặc đang có lịch bảo trì.");
        }
        WorkType type = input.type() != null ? input.type()
                : item.status() == Status.BROKEN ? WorkType.REPAIR : WorkType.MAINTENANCE;
        long work = insert(db.sql("""
                INSERT INTO maintenance_records(equipment_id,created_by_user_id,type,status,scheduled_at,estimated_cost,description)
                VALUES (:id,:actor,:type,'SCHEDULED',:at,:cost,:description)
                """).param("id", id).param("actor", actor).param("type", type.name())
                .param("at", Timestamp.from(input.scheduledAt())).param("cost", amount(input.estimatedCostVnd()))
                .param("description", input.description().strip()));
        setStatus(id, Status.IN_MAINTENANCE);
        audit(actor, id, "EQUIPMENT_MAINTENANCE_SCHEDULED");
        return work(work);
    }

    @Transactional
    public Work complete(long record, CompletionWrite input, long actor) {
        long equipment = Long.parseLong(work(record).equipmentId());
        lock(equipment);
        Work current = work(record);
        if (!"SCHEDULED".equals(current.status()) && !"IN_PROGRESS".equals(current.status())) {
            throw transition("Chỉ hoàn thành được lịch bảo trì đang mở.");
        }
        Timestamp createdAt = db.sql("SELECT created_at FROM maintenance_records WHERE id=:id")
                .param("id", record).query(Timestamp.class).single();
        Instant stamp = input.finishedAt() == null ? clock.instant() : input.finishedAt();
        LocalDate finishedOn = stamp.atZone(ClubHours.ZONE).toLocalDate();
        if (stamp.isBefore(createdAt.toInstant()) || stamp.isAfter(clock.instant())
                || (input.nextMaintenanceOn() != null && !input.nextMaintenanceOn().isAfter(finishedOn))) {
            throw invalid("Ngày hoàn thành hoặc lịch bảo trì tiếp theo không hợp lệ.");
        }
        db.sql("""
                UPDATE maintenance_records SET status='COMPLETED',completed_by_user_id=:actor,finished_at=:at,
                    actual_cost=:cost,result=:result,next_maintenance_on=:next WHERE id=:id
                """).param("actor", actor).param("at", Timestamp.from(stamp)).param("cost", amount(input.actualCostVnd()))
                .param("result", input.result().strip()).param("next", input.nextMaintenanceOn()).param("id", record).update();
        if ("REPAIR".equals(current.type())) {
            db.sql("""
                    UPDATE maintenance_records SET status='COMPLETED',completed_by_user_id=:actor,finished_at=:at,result=:result
                    WHERE equipment_id=:equipment AND type='FAULT' AND status='REPORTED' AND created_at<=:created
                    """).param("actor", actor).param("at", Timestamp.from(stamp)).param("created", createdAt)
                    .param("result", "Đã xử lý trong phiếu sửa chữa #" + record).param("equipment", equipment).update();
        }
        boolean remainsBroken = db.sql("""
                SELECT EXISTS(SELECT 1 FROM maintenance_records WHERE equipment_id=:id AND type='FAULT' AND status='REPORTED')
                """).param("id", equipment).query(Boolean.class).single();
        db.sql("UPDATE equipment SET status=:status,next_maintenance_on=:next WHERE id=:id")
                .param("status", remainsBroken ? "BROKEN" : "AVAILABLE").param("next", input.nextMaintenanceOn())
                .param("id", equipment).update();
        audit(actor, equipment, "EQUIPMENT_MAINTENANCE_COMPLETED");
        return work(record);
    }

    private Item lock(long id) {
        db.sql("SELECT id FROM equipment WHERE id=:id FOR UPDATE").param("id", id).query(Long.class).optional()
                .orElseThrow(EquipmentService::notFound);
        return find(id);
    }

    private boolean hasOpenWork(long id) {
        return db.sql("""
                SELECT EXISTS(SELECT 1 FROM maintenance_records WHERE equipment_id=:id AND status IN ('SCHEDULED','IN_PROGRESS'))
                """).param("id", id).query(Boolean.class).single();
    }

    private Work work(long id) {
        return db.sql("SELECT * FROM maintenance_records WHERE id=:id").param("id", id)
                .query(this::mapWork).optional().orElseThrow(EquipmentService::notFound);
    }

    private void setStatus(long id, Status status) {
        db.sql("UPDATE equipment SET status=:status WHERE id=:id").param("id", id).param("status", status.name()).update();
    }

    private void audit(long actor, long id, String action) {
        db.sql("""
                INSERT INTO audit_logs(actor_user_id,action,object_type,object_id,outcome)
                VALUES (:actor,:action,'EQUIPMENT',:id,'SUCCESS')
                """).param("actor", actor).param("action", action).param("id", id).update();
    }

    private JdbcClient.StatementSpec equipmentFilters(JdbcClient.StatementSpec sql, String q, String type, Status status,
                                                        LocalDate dueBefore) {
        return sql.param("q", q).param("type", type).param("status", status == null ? null : status.name())
                .param("due", dueBefore);
    }

    private JdbcClient.StatementSpec bind(JdbcClient.StatementSpec sql, Write input) {
        return sql.param("code", input.code().strip()).param("name", input.name().strip()).param("type", input.type().strip())
                .param("purchased", input.purchasedOn()).param("cost", amount(input.costVnd()))
                .param("next", input.nextMaintenanceOn()).param("room", input.roomId());
    }

    private void validate(Write input) {
        if (!validator.validate(input).isEmpty() || blank(input.code()) || blank(input.name()) || blank(input.type())) {
            throw invalid("Mã, tên, loại và dữ liệu thiết bị phải hợp lệ.");
        }
        if (input.roomId() != null && !db.sql("SELECT EXISTS(SELECT 1 FROM rooms WHERE id=:id AND status='ACTIVE')")
                .param("id", input.roomId()).query(Boolean.class).single()) {
            throw invalid("Chọn phòng tập đang hoạt động.");
        }
        if (input.purchasedOn() != null && input.purchasedOn().isAfter(LocalDate.now(clock.withZone(ClubHours.ZONE)))) {
            throw invalid("Ngày mua không được nằm trong tương lai.");
        }
    }

    private Item map(ResultSet row, int index) throws SQLException {
        var status = Status.valueOf(row.getString("status"));
        LocalDate next = row.getObject("next_maintenance_on", LocalDate.class);
        boolean due = next != null && !next.isAfter(LocalDate.now(clock.withZone(ClubHours.ZONE))) && status != Status.RETIRED;
        return new Item(row.getString("id"), row.getString("code"), row.getString("name"), row.getString("equipment_type"),
                row.getObject("purchased_on", LocalDate.class), money(row.getBigDecimal("purchase_price")), status, next,
                row.getString("room_id"), row.getString("room_name"), due);
    }

    private Work mapWork(ResultSet row, int index) throws SQLException {
        Timestamp finished = row.getTimestamp("finished_at");
        return new Work(row.getString("id"), row.getString("equipment_id"), row.getString("type"), row.getString("status"),
                row.getTimestamp("scheduled_at").toInstant(), finished == null ? null : finished.toInstant(),
                money(row.getBigDecimal("estimated_cost")), money(row.getBigDecimal("actual_cost")),
                row.getString("description"), row.getString("result"), row.getObject("next_maintenance_on", LocalDate.class));
    }

    private static boolean blank(String value) { return value == null || value.isBlank(); }
    private static BigDecimal amount(String value) { return value == null ? null : new BigDecimal(value); }
    private static String money(BigDecimal value) { return value == null ? null : value.toPlainString(); }
    private static ApiException invalid(String reason) { return new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "VALIDATION_ERROR", reason); }
    private static ApiException transition(String reason) { return new ApiException(HttpStatus.CONFLICT, "ILLEGAL_TRANSITION", reason); }
    private static ApiException duplicate() { return new ApiException(HttpStatus.CONFLICT, "DUPLICATE_RESOURCE", "Mã thiết bị đã tồn tại."); }
    private static ApiException notFound() { return new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "Không tìm thấy thiết bị hoặc lịch bảo trì."); }
}
