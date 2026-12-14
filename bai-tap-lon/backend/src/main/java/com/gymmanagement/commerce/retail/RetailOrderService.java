package com.gymmanagement.commerce.retail;

import static com.gymmanagement.commerce.retail.RetailRules.invalid;
import static com.gymmanagement.commerce.retail.RetailRules.timestamp;
import static com.gymmanagement.common.SqlWrite.insert;

import com.gymmanagement.commerce.retail.RetailDtos.Order;
import com.gymmanagement.commerce.retail.RetailDtos.OrderLine;
import com.gymmanagement.commerce.retail.RetailDtos.OrderStatus;
import com.gymmanagement.commerce.retail.RetailDtos.OrderWrite;
import com.gymmanagement.commerce.retail.RetailInventoryService.ProductState;
import com.gymmanagement.common.PageResponse;
import com.gymmanagement.finance.InvoiceStore;
import com.gymmanagement.finance.InvoiceStore.InvoiceSummary;
import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.Clock;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
class RetailOrderService {
    private static final String ORDER_FROM = "FROM orders o LEFT JOIN members m ON m.id = o.member_id";
    private static final String ORDER_SELECT = "SELECT o.*, m.full_name AS member_name";
    private final RetailStore store;
    private final RetailInventoryService inventory;
    private final RetailSettlement settlement;
    private final InvoiceStore invoices;
    private final Clock clock;

    RetailOrderService(RetailStore store, RetailInventoryService inventory, RetailSettlement settlement,
                       InvoiceStore invoices, Clock clock) {
        this.store = store;
        this.inventory = inventory;
        this.settlement = settlement;
        this.invoices = invoices;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public PageResponse<Order> list(OrderStatus state, Long member, String from, String to, int page, int pageSize) {
        var args = new HashMap<String, Object>();
        var where = new StringBuilder(" WHERE 1 = 1");
        if (state != null) {
            args.put("status", state.name());
            where.append(" AND o.status = :status");
        }
        if (member != null) {
            args.put("member", member);
            where.append(" AND o.member_id = :member");
        }
        RetailRules.dateRange(where, args, "o.created_at", from, to);
        var headers = store.page(ORDER_SELECT, ORDER_FROM + where, "o.created_at DESC, o.id DESC",
            args, (row, n) -> header(row), page, pageSize);
        if (headers.data().isEmpty()) {
            return PageResponse.of(List.of(), page, pageSize, headers.pagination().totalItems());
        }

        List<Long> ids = headers.data().stream().map(OrderHeader::id).toList();
        var lines = store.sql("SELECT * FROM order_details WHERE order_id IN (:ids) ORDER BY id")
            .param("ids", ids).query((row, n) -> new LineForOrder(row.getLong("order_id"), line(row))).list();
        var byOrder = lines.stream().collect(Collectors.groupingBy(LineForOrder::orderId,
            Collectors.mapping(LineForOrder::line, Collectors.toList())));
        List<Order> result = headers.data().stream()
            .map(header -> response(header, invoice(header.id()), byOrder.getOrDefault(header.id(), List.of())))
            .toList();
        return PageResponse.of(result, page, pageSize, headers.pagination().totalItems());
    }

    @Transactional(readOnly = true)
    public Order get(long id) {
        OrderHeader header = header(id);
        return response(header, invoice(id), lines(id));
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Order create(long actor, OrderWrite input) {
        var quantities = new TreeMap<Long, Integer>();
        for (var line : input.items()) {
            if (quantities.putIfAbsent(line.productId(), line.quantity()) != null) {
                throw invalid("Mỗi sản phẩm chỉ được xuất hiện một lần trong đơn.");
            }
        }
        if (input.memberId() != null) {
            var member = store.sql("SELECT status FROM members WHERE id = :id FOR UPDATE")
                .param("id", input.memberId()).query(String.class).optional().orElseThrow(RetailRules::missing);
            if (!"ACTIVE".equals(member)) {
                throw invalid("Hội viên của đơn không còn hoạt động.");
            }
        }

        var products = new TreeMap<Long, ProductState>();
        for (long productId : quantities.keySet()) {
            ProductState product = inventory.lockProduct(productId);
            RetailInventoryService.requireActive(product);
            products.put(productId, product);
        }
        Instant now = clock.instant();
        var today = now.atZone(RetailRules.CLUB_ZONE).toLocalDate();
        BigDecimal total = BigDecimal.ZERO;
        for (var entry : products.entrySet()) {
            int quantity = quantities.get(entry.getKey());
            inventory.requireAvailable(entry.getKey(), quantity, today);
            total = total.add(entry.getValue().price().multiply(BigDecimal.valueOf(quantity)));
        }
        RetailRules.money(total.toPlainString(), false);

        long id = insert(store.sql("""
            INSERT INTO orders (member_id,created_by_user_id,order_no,created_at,updated_at)
            VALUES (:member,:actor,:code,:now,:now)
            """).param("member", input.memberId(), Types.BIGINT).param("actor", actor)
            .param("code", "POS-" + UUID.randomUUID()).param("now", timestamp(now)));
        for (ProductState product : products.values()) {
            store.sql("""
                INSERT INTO order_details (order_id,product_id,product_name,unit_price,quantity,created_at,updated_at)
                VALUES (:orderId,:product,:name,:price,:quantity,:now,:now)
                """).param("orderId", id).param("product", product.id()).param("name", product.name())
                .param("price", product.price()).param("quantity", quantities.get(product.id()))
                .param("now", timestamp(now)).update();
        }
        InvoiceSummary invoice = invoices.openOrder(id, "RETAIL", total, now);
        store.audit(actor, "POS_ORDER_CREATED", "POS_ORDER", id, null);
        return response(header(id), invoice, lines(id));
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Order cancel(long actor, long id, String reason) {
        long invoiceId = Long.parseLong(invoice(id).id());
        store.sql("SELECT id FROM invoices WHERE id = :id FOR UPDATE").param("id", invoiceId)
            .query(Long.class).optional().orElseThrow(RetailRules::missing);
        String status = settlement.lockOrder(id);
        if (!"CANCELLED".equals(status)) {
            RetailSettlement.requirePending(status);
            invoices.voidUnpaid(invoiceId);
            store.sql("UPDATE orders SET status = 'CANCELLED', updated_at = :now WHERE id = :id")
                .param("id", id).param("now", timestamp(clock.instant())).update();
            store.audit(actor, "POS_ORDER_CANCELLED", "POS_ORDER", id, reason);
        }
        return get(id);
    }

    private OrderHeader header(long id) {
        return store.sql(ORDER_SELECT + " " + ORDER_FROM + " WHERE o.id = :id").param("id", id)
            .query((row, n) -> header(row)).optional().orElseThrow(RetailRules::missing);
    }

    private InvoiceSummary invoice(long orderId) {
        return invoices.forOrder(orderId, "RETAIL").orElseThrow(RetailRules::missing);
    }

    private List<OrderLine> lines(long orderId) {
        return store.sql("SELECT * FROM order_details WHERE order_id = :id ORDER BY id").param("id", orderId)
            .query((row, n) -> line(row)).list();
    }

    private static OrderHeader header(ResultSet row) throws SQLException {
        return new OrderHeader(row.getLong("id"), row.getString("order_no"), row.getString("member_id"),
            row.getString("member_name"), row.getString("status"), row.getTimestamp("created_at").toInstant());
    }

    private static OrderLine line(ResultSet row) throws SQLException {
        int quantity = row.getInt("quantity");
        BigDecimal price = row.getBigDecimal("unit_price");
        return new OrderLine(row.getString("id"), row.getString("product_id"), row.getString("product_name"),
            price.toPlainString(), quantity, price.multiply(BigDecimal.valueOf(quantity)).toPlainString());
    }

    private static Order response(OrderHeader header, InvoiceSummary invoice, List<OrderLine> lines) {
        return new Order(Long.toString(header.id()), header.code(), header.code(), header.memberId(), header.memberName(),
            header.status(), header.createdAt(), invoice.totalVnd(), lines, invoice);
    }

    private record OrderHeader(long id, String code, String memberId, String memberName, String status, Instant createdAt) {}
    private record LineForOrder(long orderId, OrderLine line) {}
}
