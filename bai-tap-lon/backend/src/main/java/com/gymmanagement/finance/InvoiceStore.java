package com.gymmanagement.finance;

import static com.gymmanagement.common.SqlWrite.insert;

import com.gymmanagement.common.ApiException;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class InvoiceStore {

    static final String INVOICE_SELECT = """
            SELECT i.*, COALESCE(m.member_id, o.member_id, f.member_id) member_id,
              COALESCE(i.membership_transaction_id,i.order_id,i.food_order_id) source_id,
              COALESCE((SELECT SUM(p.amount) FROM payments p WHERE p.invoice_id=i.id AND p.status='CONFIRMED'),0) paid
            FROM invoices i
            LEFT JOIN membership_transactions t ON t.id=i.membership_transaction_id
            LEFT JOIN member_memberships m ON m.id=t.membership_id
            LEFT JOIN orders o ON o.id=i.order_id
            LEFT JOIN food_orders f ON f.id=i.food_order_id
            """;

    private final JdbcClient db;

    public InvoiceStore(JdbcClient db) {
        this.db = db;
    }

    public InvoiceSummary open(long transactionId, String category, BigDecimal amount, Instant now, LocalDate dueOn) {
        long id = insert(db.sql("""
                INSERT INTO invoices (invoice_no,membership_transaction_id,total_amount,revenue_category,issued_at)
                VALUES (:code,:transaction,:amount,:category,:now)
                """).param("code", "HD-" + UUID.randomUUID()).param("transaction", transactionId)
                .param("amount", amount).param("category", category).param("now", Timestamp.from(now)));
        db.sql("INSERT INTO debts(invoice_id,due_on) VALUES (:id,:due)")
                .param("id", id).param("due", dueOn).update();
        return get(id);
    }

    public InvoiceSummary openOrder(long sourceId, String category, BigDecimal amount, Instant now) {
        String column = sourceColumn(category);
        long id = insert(db.sql("""
                INSERT INTO invoices (invoice_no,%s,total_amount,revenue_category,issued_at)
                VALUES (:code,:source,:amount,:category,:now)
                """.formatted(column)).param("code", "HD-" + UUID.randomUUID()).param("source", sourceId)
                .param("amount", amount).param("category", category).param("now", Timestamp.from(now)));
        return get(id);
    }

    public Optional<InvoiceSummary> forOrder(long sourceId, String category) {
        return db.sql(INVOICE_SELECT + " WHERE i." + sourceColumn(category) + "=:id")
                .param("id", sourceId).query(InvoiceStore::map).optional();
    }

    private static String sourceColumn(String category) {
        return switch (category) {
            case "RETAIL" -> "order_id";
            case "FOOD" -> "food_order_id";
            default -> throw new IllegalArgumentException("Unsupported order category");
        };
    }

    public InvoiceSummary get(long id) {
        return db.sql(INVOICE_SELECT + " WHERE i.id=:id").param("id", id).query(InvoiceStore::map)
                .optional().orElseThrow(InvoiceStore::notFound);
    }

    public Optional<InvoiceSummary> forMembership(long membershipId) {
        return db.sql(INVOICE_SELECT + " WHERE t.membership_id=:id").param("id", membershipId)
                .query(InvoiceStore::map).optional();
    }

    public void voidUnpaid(long invoice) {
        int changed = db.sql("UPDATE invoices SET status='VOID' WHERE id=:id AND status='OPEN'")
                .param("id", invoice).update();
        if (changed != 1) {
            throw new ApiException(HttpStatus.CONFLICT, "ILLEGAL_TRANSITION", "Hóa đơn đã phát sinh thanh toán.");
        }
        db.sql("UPDATE debts SET status='VOID' WHERE invoice_id=:id").param("id", invoice).update();
    }

    static InvoiceSummary map(java.sql.ResultSet row, int index) throws java.sql.SQLException {
        BigDecimal total = row.getBigDecimal("total_amount");
        BigDecimal paid = row.getBigDecimal("paid");
        String status = row.getString("status");
        return new InvoiceSummary(row.getString("id"), row.getString("invoice_no"), row.getString("revenue_category"),
                row.getString("source_id"), row.getString("member_id"), total.toPlainString(), paid.toPlainString(),
                ("VOID".equals(status) ? BigDecimal.ZERO : total.subtract(paid)).toPlainString(),
                status, row.getTimestamp("issued_at").toInstant());
    }

    static ApiException notFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "Không tìm thấy hóa đơn.");
    }

    public record InvoiceSummary(String id, String code, String type, String sourceId, String memberId,
                                 String totalVnd, String paidVnd, String balanceVnd, String status, Instant issuedAt) {}
}
