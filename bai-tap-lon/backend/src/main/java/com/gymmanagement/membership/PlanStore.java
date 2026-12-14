package com.gymmanagement.membership;

import static com.gymmanagement.common.SqlWrite.insert;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.gymmanagement.common.ApiException;
import com.gymmanagement.common.PageResponse;
import com.gymmanagement.common.PhaseActor;
import com.gymmanagement.membership.ClubHours.Window;
import com.gymmanagement.membership.MembershipDtos.DurationUnit;
import com.gymmanagement.membership.MembershipDtos.Plan;
import com.gymmanagement.membership.MembershipDtos.PlanSnapshot;
import com.gymmanagement.membership.MembershipDtos.PlanWrite;
import com.gymmanagement.membership.MembershipDtos.ServiceCode;
import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Locale;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class PlanStore {

    private static final String PLAN_COLUMNS = """
            SELECT p.*,
              COALESCE((SELECT JSON_ARRAYAGG(e.service_code)
                        FROM membership_plan_entitlements e WHERE e.plan_id=p.id), JSON_ARRAY()) services_json,
              COALESCE((SELECT JSON_ARRAYAGG(JSON_OBJECT('weekday', h.weekday,
                        'opensAt', CONCAT(LPAD(FLOOR(h.opens_minute/60),2,'0'), ':', LPAD(MOD(h.opens_minute,60),2,'0')),
                        'closesAt', CONCAT(LPAD(FLOOR(h.closes_minute/60),2,'0'), ':', LPAD(MOD(h.closes_minute,60),2,'0'))))
                        FROM membership_plan_access_hours h WHERE h.plan_id=p.id), JSON_ARRAY()) hours_json
            FROM membership_plans p
            """;

    private final JdbcClient db;
    private final ObjectMapper json;

    PlanStore(JdbcClient db, ObjectMapper json) {
        this.db = db;
        this.json = json;
    }

    PageResponse<Plan> list(PhaseActor actor, Boolean active, String search, int page, int size) {
        int offset = PageResponse.offset(page, size);
        Boolean activeFilter = actor.isOperator() ? active : Boolean.TRUE;
        String query = search == null || search.isBlank() ? null : search.strip();
        String where = """
                WHERE (:active IS NULL OR p.is_active=:active)
                  AND (:q IS NULL OR LOCATE(:q,p.code)>0 OR LOCATE(:q,p.name)>0)
                """;
        long total = db.sql("SELECT COUNT(*) FROM membership_plans p " + where)
                .param("active", activeFilter).param("q", query).query(Long.class).single();
        var plans = db.sql(PLAN_COLUMNS + where + " ORDER BY p.name,p.id LIMIT :limit OFFSET :offset")
                .param("active", activeFilter).param("q", query).param("limit", size).param("offset", offset)
                .query(this::map).list();
        return PageResponse.of(plans, page, size, total);
    }

    Plan get(long id, PhaseActor actor) {
        Plan plan = getAny(id);
        if (!actor.isOperator() && !plan.isActive()) {
            throw notFound();
        }
        return plan;
    }

    Plan forPurchase(long id) {
        lock(id);
        Plan plan = getAny(id);
        if (!plan.isActive()) {
            throw new ApiException(HttpStatus.CONFLICT, "ILLEGAL_TRANSITION", "Gói tập đã ngừng bán.");
        }
        return plan;
    }

    @Transactional
    public Plan create(PlanWrite input) {
        Plan plan = validate(input, null);
        try {
            long id = insert(planParameters(db.sql("""
                    INSERT INTO membership_plans (code,name,description,duration_value,duration_unit,list_price,
                      pt_session_limit,is_active)
                    VALUES (:code,:name,:description,:duration,:unit,:price,:pt,:active)
                    """), plan));
            saveRelations(id, plan);
            return getAny(id);
        } catch (DuplicateKeyException duplicate) {
            throw duplicateCode();
        }
    }

    @Transactional
    public Plan update(long id, PlanWrite input) {
        lock(id);
        Plan plan = validate(input, getAny(id));
        try {
            planParameters(db.sql("""
                    UPDATE membership_plans SET code=:code,name=:name,description=:description,duration_value=:duration,
                      duration_unit=:unit,list_price=:price,pt_session_limit=:pt,is_active=:active WHERE id=:id
                    """), plan).param("id", id).update();
            db.sql("DELETE FROM membership_plan_entitlements WHERE plan_id=:id").param("id", id).update();
            db.sql("DELETE FROM membership_plan_access_hours WHERE plan_id=:id").param("id", id).update();
            saveRelations(id, plan);
            return getAny(id);
        } catch (DuplicateKeyException duplicate) {
            throw duplicateCode();
        }
    }

    @Transactional
    public void delete(long id) {
        lock(id);
        try {
            db.sql("DELETE FROM membership_plans WHERE id=:id").param("id", id).update();
        } catch (DataIntegrityViolationException inUse) {
            throw new ApiException(HttpStatus.CONFLICT, "DEPENDENT_RECORDS",
                    "Gói đã phát sinh đăng ký. Có thể ngừng bán để giữ lịch sử.");
        }
    }

    PlanSnapshot snapshot(String stored) {
        return decode(stored, new TypeReference<>() {});
    }

    String writeJson(Object value) {
        try {
            return json.writeValueAsString(value);
        } catch (JsonProcessingException error) {
            throw new IllegalStateException("Cannot serialize membership snapshot", error);
        }
    }

    private <T> T decode(String source, TypeReference<T> type) {
        try {
            return json.readValue(source, type);
        } catch (JsonProcessingException error) {
            throw new IllegalStateException("Cannot read membership snapshot", error);
        }
    }

    private Plan getAny(long id) {
        return db.sql(PLAN_COLUMNS + " WHERE p.id=:id").param("id", id).query(this::map).optional()
                .orElseThrow(PlanStore::notFound);
    }

    private void lock(long id) {
        db.sql("SELECT id FROM membership_plans WHERE id=:id FOR UPDATE").param("id", id).query(Long.class)
                .optional().orElseThrow(PlanStore::notFound);
    }

    private Plan map(ResultSet rs, int index) throws SQLException {
        List<ServiceCode> services = decode(rs.getString("services_json"), new TypeReference<>() {});
        List<Window> windows = decode(rs.getString("hours_json"), new TypeReference<>() {});
        return new Plan(rs.getString("id"), rs.getString("code"), rs.getString("name"), rs.getString("description"),
                services.stream().sorted().toList(), rs.getInt("duration_value"),
                DurationUnit.valueOf(rs.getString("duration_unit")), rs.getObject("pt_session_limit", Integer.class),
                rs.getBigDecimal("list_price").toPlainString(), ClubHours.validate(windows), rs.getBoolean("is_active"));
    }

    private JdbcClient.StatementSpec planParameters(JdbcClient.StatementSpec sql, Plan plan) {
        return sql.param("code", plan.code()).param("name", plan.name()).param("description", plan.description())
                .param("duration", plan.durationValue()).param("unit", plan.durationUnit().name())
                .param("price", new BigDecimal(plan.priceVnd())).param("pt", plan.ptSessions())
                .param("active", plan.isActive());
    }

    private void saveRelations(long id, Plan plan) {
        for (ServiceCode service : plan.serviceCodes()) {
            db.sql("INSERT INTO membership_plan_entitlements(plan_id,service_code) VALUES (:id,:service)")
                    .param("id", id).param("service", service.name()).update();
        }
        for (Window window : plan.accessWindows()) {
            db.sql("""
                    INSERT INTO membership_plan_access_hours(plan_id,weekday,opens_minute,closes_minute)
                    VALUES (:id,:day,:open,:close)
                    """).param("id", id).param("day", window.weekday()).param("open", ClubHours.parseMinute(window.opensAt()))
                    .param("close", ClubHours.parseMinute(window.closesAt())).update();
        }
    }

    private static Plan validate(PlanWrite input, Plan previous) {
        String code = choose(input.code(), previous == null ? null : previous.code());
        String name = choose(input.name(), previous == null ? null : previous.name());
        String description = choose(input.description(), previous == null ? null : previous.description());
        var services = choose(input.serviceCodes(), previous == null ? null : previous.serviceCodes());
        Integer duration = choose(input.durationValue(), previous == null ? null : previous.durationValue());
        DurationUnit unit = choose(input.durationUnit(), previous == null ? null : previous.durationUnit());
        String price = choose(input.priceVnd(), previous == null ? null : previous.priceVnd());
        List<Window> windows = choose(input.accessWindows(), previous == null ? List.of() : previous.accessWindows());
        boolean active = choose(input.isActive(), previous == null || previous.isActive());
        Integer pt = choose(input.ptSessions(), previous == null ? null : previous.ptSessions());
        if (code == null || name == null || services == null || duration == null || unit == null || price == null
                || (unit == DurationUnit.MONTH && duration > 60)) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "VALIDATION_ERROR", "Thông tin gói tập chưa đầy đủ.");
        }
        if (services.contains(ServiceCode.PT) && pt == null) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "VALIDATION_ERROR",
                    "Gói PT cần khai báo số buổi.");
        }
        return new Plan(null, code.toUpperCase(Locale.ROOT), name.strip(), description,
                services.stream().distinct().sorted().toList(), duration, unit, services.contains(ServiceCode.PT) ? pt : null,
                price, ClubHours.validate(windows), active);
    }

    private static <T> T choose(T value, T fallback) {
        return value == null ? fallback : value;
    }

    private static ApiException duplicateCode() {
        return new ApiException(HttpStatus.CONFLICT, "DUPLICATE_RESOURCE", "Mã gói tập đã tồn tại.");
    }

    private static ApiException notFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "Không tìm thấy gói tập.");
    }
}
