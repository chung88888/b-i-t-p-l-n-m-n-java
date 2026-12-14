package com.gymmanagement.commerce.retail;

import static com.gymmanagement.commerce.retail.RetailRules.conflict;
import static com.gymmanagement.commerce.retail.RetailRules.timestamp;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RetailSettlement {
    private final RetailStore store;
    private final RetailInventoryService inventory;
    private final Clock clock;

    RetailSettlement(RetailStore store, RetailInventoryService inventory, Clock clock) {
        this.store = store;
        this.inventory = inventory;
        this.clock = clock;
    }

    /** Invoked after PaymentService has locked the invoice. Inventory writes share that transaction. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void settle(long orderId, long actorId) {
        requirePending(lockOrder(orderId));
        List<Quantity> quantities = store.sql("""
            SELECT id,product_id,quantity FROM order_details WHERE order_id = :id ORDER BY product_id
            """).param("id", orderId).query((row, n) -> new Quantity(row.getLong("id"),
                row.getLong("product_id"), row.getInt("quantity"))).list();
        if (quantities.isEmpty()) {
            throw conflict("ILLEGAL_TRANSITION", "Đơn bán chưa có sản phẩm.");
        }

        for (Quantity line : quantities) {
            RetailInventoryService.requireActive(inventory.lockProduct(line.product()));
        }
        Instant now = clock.instant();
        for (Quantity line : quantities) {
            inventory.consume(actorId, line.product(), line.quantity(), line.detail(), null, now);
        }

        store.sql("UPDATE orders SET status = 'COMPLETED', updated_at = :now WHERE id = :id")
            .param("now", timestamp(now)).param("id", orderId).update();
        store.audit(actorId, "POS_ORDER_COMPLETED", "POS_ORDER", orderId, null);
    }

    String lockOrder(long order) {
        return store.sql("SELECT status FROM orders WHERE id = :id FOR UPDATE").param("id", order)
            .query(String.class).optional().orElseThrow(RetailRules::missing);
    }

    static void requirePending(String status) {
        if (!"PENDING".equals(status)) {
            throw conflict("ILLEGAL_TRANSITION", "Đơn bán không còn chờ thanh toán.");
        }
    }

    private record Quantity(long detail, long product, int quantity) {}
}
