package com.gymmanagement.commerce.food;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.gymmanagement.common.ApiException;
import com.gymmanagement.common.PhaseActor;
import com.gymmanagement.finance.InvoiceStore;
import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class FoodOrderStore {

    static final String ORDER_ROWS = """
        SELECT o.*,m.full_name,m.user_id FROM food_orders o JOIN members m ON m.id=o.member_id
        """;

    private final JdbcClient db;
    private final InvoiceStore invoices;
    private final ObjectMapper json;

    FoodOrderStore(JdbcClient db, InvoiceStore invoices, ObjectMapper json) {
        this.db = db;
        this.invoices = invoices;
        this.json = json;
    }

    Row get(long id) {
        return db.sql(ORDER_ROWS + " WHERE o.id=:id").param("id", id).query(FoodOrderStore::map)
            .optional().orElseThrow(FoodOrderStore::missing);
    }

    Row lock(long id) {
        db.sql("SELECT id FROM food_orders WHERE id=:id FOR UPDATE").param("id", id).query(Long.class)
            .optional().orElseThrow(FoodOrderStore::missing);
        return get(id);
    }

    List<FoodDtos.Line> lines(long orderId) {
        return db.sql("SELECT * FROM food_order_details WHERE food_order_id=:id ORDER BY food_item_id")
            .param("id", orderId).query((r, index) -> new FoodDtos.Line(r.getString("id"), r.getString("food_item_id"),
                r.getString("food_name"), r.getBigDecimal("unit_price").toPlainString(), r.getInt("quantity"),
                r.getBigDecimal("calories"), r.getBigDecimal("protein_g"), r.getBigDecimal("carbs_g"),
                r.getBigDecimal("fat_g"))).list();
    }

    FoodDtos.Order result(Row row) {
        List<FoodDtos.Line> lines = lines(row.id());
        InvoiceStore.InvoiceSummary invoice = invoices.forOrder(row.id(), "FOOD").orElseThrow(FoodOrderStore::missing);
        return new FoodDtos.Order(Long.toString(row.id()), row.code(), Long.toString(row.memberId()),
            row.memberName(), row.pickupAt(), row.status(), row.statusChangedAt(), row.createdAt(), invoice.totalVnd(),
            sum(lines, FoodDtos.Line::calories), sum(lines, FoodDtos.Line::proteinG),
            sum(lines, FoodDtos.Line::carbohydrateG), sum(lines, FoodDtos.Line::fatG), lines, invoice);
    }

    void change(Row row, FoodDtos.State next, long actorId, Instant now, String reason) {
        db.sql("UPDATE food_orders SET status=:status,status_changed_at=:now WHERE id=:id")
            .param("status", next.name()).param("now", utc(now)).param("id", row.id()).update();
        db.sql("""
            INSERT INTO audit_logs (actor_user_id,action,object_type,object_id,outcome,metadata)
            VALUES (:actor,'FOOD_ORDER_STATUS_CHANGED','FOOD_ORDER',:id,:status,:metadata)
            """).param("actor", actorId).param("id", row.id()).param("status", next.name())
            .param("metadata", metadata(reason)).update();
        if (row.userId() != null && (next == FoodDtos.State.CONFIRMED || next == FoodDtos.State.COMPLETED)) {
            boolean confirmed = next == FoodDtos.State.CONFIRMED;
            db.sql("""
                INSERT INTO notifications (recipient_user_id,type,title,message,related_object_type,related_object_id,dedupe_key)
                VALUES (:userId,:type,:title,:message,'FOOD_ORDER',:orderId,:key)
                """).param("userId", row.userId()).param("type", "FOOD_ORDER_" + next.name())
                .param("title", confirmed ? "Đơn đồ ăn đã được xác nhận" : "Đơn đồ ăn đã hoàn thành")
                .param("message", "Đơn " + row.code() + (confirmed ? " đã được xác nhận tại quầy." : " đã được hoàn thành."))
                .param("orderId", row.id()).param("key", "FOOD_ORDER:" + row.id() + ":" + next.name()).update();
        }
    }

    static boolean canManage(PhaseActor actor) {
        return actor.managesClub() || actor.has("ROLE_STAFF") && actor.has("FOOD_ORDERS_MANAGE");
    }

    static void requireRead(Row row, PhaseActor actor) {
        if (!canManage(actor) && !(actor.has("ROLE_MEMBER") && row.userId() != null && row.userId() == actor.userId())) {
            throw missing();
        }
    }

    static Row map(ResultSet r, int index) throws SQLException {
        return new Row(r.getLong("id"), r.getString("order_no"), r.getLong("member_id"),
            r.getString("full_name"), r.getObject("user_id", Long.class), instant(r, "pickup_at"),
            FoodDtos.State.valueOf(r.getString("status")), instant(r, "status_changed_at"), instant(r, "created_at"));
    }

    static ApiException missing() {
        return FoodDtos.missing("Không tìm thấy đơn đồ ăn.");
    }

    static Instant instant(ResultSet r, String column) throws SQLException {
        return r.getObject(column, LocalDateTime.class).toInstant(ZoneOffset.UTC);
    }

    static LocalDateTime utc(Instant instant) {
        return LocalDateTime.ofInstant(instant, ZoneOffset.UTC);
    }

    private static BigDecimal sum(List<FoodDtos.Line> lines, Function<FoodDtos.Line, BigDecimal> amount) {
        return lines.stream().map(line -> amount.apply(line).multiply(BigDecimal.valueOf(line.quantity())))
            .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private String metadata(String reason) {
        if (reason == null || reason.isBlank()) {
            return null;
        }
        try {
            return json.writeValueAsString(Map.of("reason", reason.strip()));
        } catch (JsonProcessingException failure) {
            throw new IllegalStateException("Không ghi được lý do thay đổi đơn đồ ăn.");
        }
    }

    record Row(long id, String code, long memberId, String memberName, Long userId, Instant pickupAt,
               FoodDtos.State status, Instant statusChangedAt, Instant createdAt) {}
}
