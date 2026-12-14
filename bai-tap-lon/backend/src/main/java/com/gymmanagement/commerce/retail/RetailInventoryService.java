package com.gymmanagement.commerce.retail;

import static com.gymmanagement.commerce.retail.RetailRules.conflict;
import static com.gymmanagement.commerce.retail.RetailRules.invalid;
import static com.gymmanagement.commerce.retail.RetailRules.money;
import static com.gymmanagement.commerce.retail.RetailRules.nullable;
import static com.gymmanagement.commerce.retail.RetailRules.timestamp;
import static com.gymmanagement.common.SqlWrite.insert;

import com.gymmanagement.commerce.retail.RetailDtos.Movement;
import com.gymmanagement.commerce.retail.RetailDtos.MovementType;
import com.gymmanagement.commerce.retail.RetailDtos.MovementWrite;
import com.gymmanagement.commerce.retail.StockAllocation.Lot;
import com.gymmanagement.commerce.retail.StockAllocation.Take;
import com.gymmanagement.common.PageResponse;
import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
class RetailInventoryService {
    private static final String MOVEMENT_SELECT = """
        SELECT movement.*, l.product_id, p.name AS product_name, l.lot_code, l.expires_on
        """;
    private static final String MOVEMENT_FROM = """
        FROM inventory_transactions movement
        JOIN inventory_lots l ON l.id = movement.lot_id
        JOIN products p ON p.id = l.product_id
        """;
    private final RetailStore store;
    private final Clock clock;

    RetailInventoryService(RetailStore store, Clock clock) {
        this.store = store;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public PageResponse<Movement> list(Long productId, Long lotId, MovementType type, String from, String to,
                                       int page, int pageSize) {
        var args = new HashMap<String, Object>();
        var where = new StringBuilder(" WHERE 1 = 1");
        if (productId != null) {
            args.put("product", productId);
            where.append(" AND l.product_id = :product");
        }
        if (lotId != null) {
            args.put("lot", lotId);
            where.append(" AND l.id = :lot");
        }
        if (type != null) {
            args.put("type", type.name());
            where.append(" AND movement.type = :type");
        }
        RetailRules.dateRange(where, args, "movement.created_at", from, to);
        return store.page(MOVEMENT_SELECT, MOVEMENT_FROM + where, "movement.created_at DESC, movement.id DESC",
            args, (row, n) -> movement(row), page, pageSize);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public List<Movement> create(long actor, MovementWrite input) {
        if (input.type() != MovementType.RECEIPT && input.type() != MovementType.ISSUE) {
            throw invalid("Chỉ có thể ghi trực tiếp nghiệp vụ nhập hoặc xuất kho.");
        }
        ProductState product = lockProduct(input.productId());
        Instant now = clock.instant();
        if (input.type() == MovementType.RECEIPT) {
            requireActive(product);
            return List.of(receive(actor, product, input, now));
        }
        if (input.lotCode() != null || input.supplierId() != null || input.expiresOn() != null || input.unitCostVnd() != null) {
            throw invalid("Thông tin lô mới chỉ áp dụng khi nhập kho.");
        }
        return consume(actor, product.id(), input.quantity(), null, nullable(input.reason()), now).stream()
            .map(this::readMovement).toList();
    }

    ProductState lockProduct(long id) {
        return store.sql("""
            SELECT id,name,status,sale_price,default_supplier_id FROM products WHERE id = :id FOR UPDATE
            """).param("id", id).query((row, n) -> new ProductState(row.getLong("id"), row.getString("name"),
                "ACTIVE".equals(row.getString("status")), row.getBigDecimal("sale_price"),
                row.getObject("default_supplier_id", Long.class)))
            .optional().orElseThrow(RetailRules::missing);
    }

    void requireAvailable(long product, int quantity, LocalDate today) {
        long available = store.sql("""
            SELECT COALESCE(SUM(quantity_available),0) FROM inventory_lots
            WHERE product_id = :product AND (expires_on IS NULL OR expires_on >= :today)
            """).param("product", product).param("today", today).query(Long.class).single();
        if (available < quantity) {
            throw conflict("INSUFFICIENT_STOCK", "Tồn khả dụng chưa hết hạn không đủ.");
        }
    }

    List<Long> consume(long actor, long product, int quantity, Long orderDetailId, String reason, Instant now) {
        LocalDate today = now.atZone(RetailRules.CLUB_ZONE).toLocalDate();
        List<Lot> lots = store.sql("""
            SELECT id,expires_on,unit_cost,quantity_available FROM inventory_lots
            WHERE product_id = :product AND quantity_available > 0 AND (expires_on IS NULL OR expires_on >= :today)
            ORDER BY id FOR UPDATE
            """).param("product", product).param("today", today).query((row, n) ->
                new Lot(row.getLong("id"), row.getObject("expires_on", LocalDate.class),
                    row.getInt("quantity_available"), row.getBigDecimal("unit_cost"))).list();
        List<Take> allocation = StockAllocation.select(quantity, today, lots);
        MovementType type = orderDetailId == null ? MovementType.ISSUE : MovementType.SALE;
        var entries = new ArrayList<Long>();
        for (Take take : allocation) {
            int changed = store.sql("""
                UPDATE inventory_lots SET quantity_available = quantity_available - :quantity, updated_at = :now
                WHERE id = :id AND quantity_available >= :quantity
                """).param("quantity", take.quantity()).param("now", timestamp(now)).param("id", take.lot().id()).update();
            if (changed != 1) {
                throw conflict("INSUFFICIENT_STOCK", "Tồn khả dụng đã thay đổi. Vui lòng kiểm tra lại.");
            }
            long entryId = addMovement(actor, take.lot().id(), orderDetailId, type, -take.quantity(),
                take.lot().unitCost(), reason, now);
            entries.add(entryId);
        }
        return entries;
    }

    static void requireActive(ProductState product) {
        if (!product.active()) {
            throw conflict("ILLEGAL_TRANSITION", "Sản phẩm đã ngừng bán hoặc được lưu trữ.");
        }
    }

    private Movement receive(long actor, ProductState product, MovementWrite input, Instant now) {
        String lotCode = nullable(input.lotCode());
        if (lotCode == null) {
            throw invalid("Cần nhập mã lô khi nhập kho.");
        }
        if (input.expiresOn() != null && input.expiresOn().isBefore(now.atZone(RetailRules.CLUB_ZONE).toLocalDate())) {
            throw invalid("Lô nhập phải còn hạn sử dụng.");
        }
        BigDecimal unitCost = money(input.unitCostVnd(), true);
        Long supplier = input.supplierId() == null ? product.supplierId() : input.supplierId();
        if (supplier != null && !store.exists("SELECT 1 FROM suppliers WHERE id = :id AND is_active = 1", Map.of("id", supplier))) {
            throw invalid("Nhà cung cấp của lô không tồn tại hoặc đã ngừng hoạt động.");
        }
        long lot;
        try {
            lot = insert(store.sql("""
                INSERT INTO inventory_lots (product_id,supplier_id,lot_code,received_at,expires_on,unit_cost,
                    quantity_available,created_at,updated_at)
                VALUES (:product,:supplier,:code,:now,:expires,:cost,:quantity,:now,:now)
                """).param("product", product.id()).param("supplier", supplier, Types.BIGINT)
                .param("code", lotCode).param("now", timestamp(now)).param("expires", input.expiresOn(), Types.DATE)
                .param("cost", unitCost).param("quantity", input.quantity()));
        } catch (DuplicateKeyException duplicate) {
            throw conflict("DUPLICATE_RESOURCE", "Mã lô đã được nhập cho sản phẩm này.");
        }
        return readMovement(addMovement(actor, lot, null, MovementType.RECEIPT, input.quantity(), unitCost,
            nullable(input.reason()), now));
    }

    private long addMovement(long actor, long lot, Long detail, MovementType type, int delta, BigDecimal cost,
                             String reason, Instant now) {
        return insert(store.sql("""
            INSERT INTO inventory_transactions (lot_id,order_detail_id,recorded_by_user_id,type,quantity_delta,
                unit_cost,note,created_at,updated_at)
            VALUES (:lot,:detail,:actor,:type,:delta,:cost,:reason,:now,:now)
            """).param("lot", lot).param("detail", detail, Types.BIGINT).param("actor", actor)
            .param("type", type.name()).param("delta", delta).param("cost", cost).param("reason", reason, Types.VARCHAR)
            .param("now", timestamp(now)));
    }

    private Movement readMovement(long id) {
        return store.sql(MOVEMENT_SELECT + MOVEMENT_FROM + " WHERE movement.id = :id").param("id", id)
            .query((row, n) -> movement(row)).optional().orElseThrow(RetailRules::missing);
    }

    private static Movement movement(ResultSet row) throws SQLException {
        return new Movement(row.getString("id"), row.getString("product_id"), row.getString("product_name"),
            row.getString("lot_id"), row.getString("lot_code"), row.getString("type"), row.getInt("quantity_delta"),
            row.getBigDecimal("unit_cost").toPlainString(), row.getString("note"), row.getTimestamp("created_at").toInstant(),
            row.getObject("expires_on", LocalDate.class), row.getString("order_detail_id"));
    }

    record ProductState(long id, String name, boolean active, BigDecimal price, Long supplierId) {}
}
