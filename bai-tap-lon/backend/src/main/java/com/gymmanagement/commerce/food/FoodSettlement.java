package com.gymmanagement.commerce.food;

import java.time.Clock;
import java.util.ArrayList;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class FoodSettlement {

    private final FoodOrderStore orders;
    private final JdbcClient db;
    private final Clock clock;

    FoodSettlement(FoodOrderStore orders, JdbcClient db, Clock clock) {
        this.orders = orders;
        this.db = db;
        this.clock = clock;
    }

    /** The payment service already holds the invoice lock. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void settle(long orderId, long actorId) {
        FoodOrderStore.Row order = orders.lock(orderId);
        if (order.status() != FoodDtos.State.PENDING) {
            throw FoodDtos.conflict("ILLEGAL_TRANSITION", "Đơn đồ ăn đã rời trạng thái chờ thanh toán.");
        }
        var lines = orders.lines(orderId);
        if (lines.isEmpty()) {
            throw FoodDtos.conflict("ILLEGAL_TRANSITION", "Đơn đồ ăn chưa có món.");
        }
        var changes = new ArrayList<StockChange>();
        for (FoodDtos.Line line : lines) {
            long itemId = FoodDtos.id(line.foodItemId());
            ItemStock item = db.sql("SELECT status,stock_quantity FROM food_items WHERE id=:id FOR UPDATE")
                .param("id", itemId).query((r, index) -> new ItemStock(r.getString(1), r.getObject(2, Integer.class)))
                .optional().orElseThrow(() -> FoodDtos.missing("Không tìm thấy món ăn."));
            if (!item.status().equals("AVAILABLE")) {
                throw FoodDtos.conflict("FOOD_ITEM_UNAVAILABLE", "Món " + line.foodName() + " đã ngừng bán.");
            }
            if (item.quantity() != null) {
                if (item.quantity() < line.quantity()) {
                    throw FoodDtos.conflict("INSUFFICIENT_STOCK", "Món " + line.foodName() + " không đủ số lượng.");
                }
                changes.add(new StockChange(itemId, FoodDtos.id(line.id()), line.quantity(), item.quantity()));
            }
        }
        for (StockChange change : changes) {
            db.sql("UPDATE food_items SET stock_quantity=:remaining WHERE id=:id")
                .param("remaining", change.available() - change.quantity()).param("id", change.itemId()).update();
            db.sql("""
                INSERT INTO food_inventory_transactions (food_item_id,food_order_detail_id,recorded_by_user_id,quantity_delta,type)
                VALUES (:item,:line,:actor,:delta,'SALE')
                """).param("item", change.itemId()).param("line", change.lineId()).param("actor", actorId)
                .param("delta", -change.quantity()).update();
        }
        orders.change(order, FoodDtos.State.CONFIRMED, actorId, clock.instant(), null);
    }

    private record ItemStock(String status, Integer quantity) {}
    private record StockChange(long itemId, long lineId, int quantity, int available) {}
}
