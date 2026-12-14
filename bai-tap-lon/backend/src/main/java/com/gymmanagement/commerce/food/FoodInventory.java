package com.gymmanagement.commerce.food;

import static com.gymmanagement.common.SqlWrite.insert;
import static com.gymmanagement.commerce.food.FoodDtos.*;

import com.gymmanagement.common.PageResponse;
import com.gymmanagement.common.PhaseActor;
import java.sql.ResultSet;
import java.sql.SQLException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class FoodInventory {

    private static final String FILTER = " WHERE (:item IS NULL OR tx.food_item_id=:item) AND (:type IS NULL OR tx.type=:type)";
    private static final String MOVEMENTS = """
        SELECT tx.*,f.name FROM food_inventory_transactions tx JOIN food_items f ON f.id=tx.food_item_id
        """;
    private final JdbcClient db;

    FoodInventory(JdbcClient db) {
        this.db = db;
    }

    @Transactional(readOnly = true)
    public PageResponse<MovementRow> list(PhaseActor actor, Long item, Movement type, int page, int size) {
        requireStock(actor);
        int offset = PageResponse.offset(page, size);
        String typeName = type == null ? null : type.name();
        long total = db.sql("SELECT COUNT(*) FROM food_inventory_transactions tx" + FILTER)
            .param("item", item).param("type", typeName).query(Long.class).single();
        var rows = db.sql(MOVEMENTS + FILTER + " ORDER BY tx.created_at DESC,tx.id DESC LIMIT :limit OFFSET :offset")
            .param("item", item).param("type", typeName).param("limit", size).param("offset", offset)
            .query(FoodInventory::movement).list();
        return PageResponse.of(rows, page, size, total);
    }

    @Transactional
    public MovementRow change(PhaseActor actor, MovementWrite input) {
        requireStock(actor);
        if (input.type() != Movement.RECEIPT && input.type() != Movement.ISSUE) {
            throw invalid("Chỉ có thể nhập hoặc xuất kho thủ công.");
        }
        long item = id(input.foodItemId());
        Stock current = db.sql("SELECT stock_quantity,status FROM food_items WHERE id=:id FOR UPDATE")
            .param("id", item).query((r, index) -> new Stock(r.getObject(1, Integer.class), r.getString(2)))
            .optional().filter(stock -> !stock.status().equals("ARCHIVED"))
            .orElseThrow(() -> missing("Không tìm thấy món ăn."));
        if (current.quantity() == null) {
            throw conflict("ILLEGAL_TRANSITION", "Món này không theo dõi tồn kho.");
        }
        int delta = input.type() == Movement.RECEIPT ? input.quantity() : -input.quantity();
        long newStock = (long) current.quantity() + delta;
        if (newStock < 0) {
            throw conflict("INSUFFICIENT_STOCK", "Tồn kho món ăn không đủ.");
        }
        if (newStock > Integer.MAX_VALUE) {
            throw invalid("Số lượng tồn vượt giới hạn.");
        }
        db.sql("UPDATE food_items SET stock_quantity=:stock WHERE id=:id").param("stock", newStock).param("id", item).update();
        long transaction = insert(db.sql("""
            INSERT INTO food_inventory_transactions(food_item_id,recorded_by_user_id,quantity_delta,type,note)
            VALUES (:item,:actor,:delta,:type,:note)
            """).param("item", item).param("actor", actor.userId()).param("delta", delta).param("type", input.type().name())
            .param("note", input.reason() == null ? null : input.reason().strip()));
        return db.sql(MOVEMENTS + " WHERE tx.id=:id").param("id", transaction).query(FoodInventory::movement).single();
    }

    private static MovementRow movement(ResultSet r, int index) throws SQLException {
        int delta = r.getInt("quantity_delta");
        return new MovementRow(r.getString("id"), r.getString("food_item_id"), r.getString("name"),
            Movement.valueOf(r.getString("type")), Math.abs(delta), delta, r.getString("note"),
            FoodOrderStore.instant(r, "created_at"));
    }

    private static void requireStock(PhaseActor actor) {
        if (!actor.managesClub() && !(actor.has("ROLE_STAFF") && actor.has("INVENTORY_WRITE"))) {
            throw forbidden();
        }
    }

    private record Stock(Integer quantity, String status) {}
}
