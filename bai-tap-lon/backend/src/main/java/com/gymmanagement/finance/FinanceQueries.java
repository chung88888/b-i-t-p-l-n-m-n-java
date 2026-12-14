package com.gymmanagement.finance;

import com.gymmanagement.common.ApiException;
import com.gymmanagement.common.PageResponse;
import com.gymmanagement.common.PhaseActor;
import com.gymmanagement.finance.InvoiceStore.InvoiceSummary;
import com.gymmanagement.membership.ClubHours;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class FinanceQueries {

    private static final String PAYMENT_FROM = """
            FROM payments p
            JOIN (%s) i ON i.id=p.invoice_id
            """.formatted(InvoiceStore.INVOICE_SELECT);

    private final JdbcClient db;
    private final InvoiceStore invoices;

    FinanceQueries(JdbcClient db, InvoiceStore invoices) {
        this.db = db;
        this.invoices = invoices;
    }

    InvoiceSummary invoice(long id, PhaseActor actor) {
        var invoice = invoices.get(id);
        authorize(invoice.memberId(), actor);
        return invoice;
    }

    PageResponse<InvoiceSummary> invoiceList(PhaseActor actor, String type,
                                             String status,
                                             Long memberId,
                                             LocalDate from,
                                             LocalDate to,
                                             int page,
                                             int pageSize) {
        var filter = filter(actor, memberId, from, to, type, status, null);
        String query = """
                FROM (%s) i WHERE (:member IS NULL OR i.member_id=:member)
                  AND (:type IS NULL OR i.revenue_category=:type) AND (:status IS NULL OR i.status=:status)
                  AND (:from IS NULL OR i.issued_at>=:from) AND (:to IS NULL OR i.issued_at<:to)
                """.formatted(InvoiceStore.INVOICE_SELECT);
        return rows(query, "i.*", "i.issued_at DESC,i.id DESC", filter, page, pageSize, InvoiceStore::map);
    }

    PaymentSummary payment(long id, PhaseActor actor) {
        PaymentSummary payment = db.sql("SELECT p.*,i.member_id,i.revenue_category " + PAYMENT_FROM + " WHERE p.id=:id")
                .param("id", id).query(this::mapPayment).optional().orElseThrow(FinanceQueries::notFound);
        authorize(payment.memberId(), actor);
        return payment;
    }

    PageResponse<PaymentSummary> paymentList(PhaseActor actor, String type,
                                             String method,
                                             Long memberId,
                                             LocalDate from,
                                             LocalDate to,
                                             int page,
                                             int pageSize) {
        return payments(filter(actor, memberId, from, to, type, null, method), page, pageSize);
    }

    PageResponse<PaymentSummary> memberPayments(long id, PhaseActor actor,
                                                int page,
                                                int pageSize) {
        var filter = filter(actor, id, null, null, null, null, null);
        return payments(filter, page, pageSize);
    }

    PageResponse<DebtSummary> debtList(PhaseActor actor, String status,
                                       Long memberId,
                                       int page,
                                       int pageSize) {
        String query = """
                FROM debts d JOIN (%s) i ON i.id=d.invoice_id
                WHERE (:member IS NULL OR i.member_id=:member) AND (:status IS NULL OR d.status=:status)
                """.formatted(InvoiceStore.INVOICE_SELECT);
        return rows(query, "d.*,i.member_id,i.total_amount,i.paid", "d.due_on,d.id",
                filter(actor, memberId, null, null, null, status, null), page, pageSize, this::mapDebt);
    }

    DebtSummary debt(long id, PhaseActor actor) {
        var debt = db.sql("""
                SELECT d.*,i.member_id,i.total_amount,i.paid
                FROM debts d JOIN (%s) i ON i.id=d.invoice_id WHERE d.id=:id
                """.formatted(InvoiceStore.INVOICE_SELECT))
                .param("id", id).query(this::mapDebt).optional().orElseThrow(FinanceQueries::notFound);
        authorize(debt.memberId(), actor);
        return debt;
    }

    private PageResponse<PaymentSummary> payments(Filter filter, int page, int size) {
        String query = PAYMENT_FROM + """
                WHERE p.status='CONFIRMED' AND (:member IS NULL OR i.member_id=:member)
                  AND (:type IS NULL OR i.revenue_category=:type) AND (:method IS NULL OR p.method=:method)
                  AND (:from IS NULL OR p.confirmed_at>=:from) AND (:to IS NULL OR p.confirmed_at<:to)
                """;
        return rows(query, "p.*,i.member_id,i.revenue_category", "p.confirmed_at DESC,p.id DESC",
                filter, page, size, this::mapPayment);
    }

    private <T> PageResponse<T> rows(String query, String columns, String ordering, Filter filter, int page, int size,
                                    org.springframework.jdbc.core.RowMapper<T> mapper) {
        int offset = PageResponse.offset(page, size);
        long total = filter.bind(db.sql("SELECT COUNT(*) " + query)).query(Long.class).single();
        var results = filter.bind(db.sql("SELECT " + columns + " " + query + " ORDER BY " + ordering
                        + " LIMIT :size OFFSET :offset"))
                .param("size", size).param("offset", offset).query(mapper).list();
        return PageResponse.of(results, page, size, total);
    }

    private Filter filter(PhaseActor actor, Long member, LocalDate from, LocalDate to, String type,
                          String status, String method) {
        if (from != null && to != null && to.isBefore(from)) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "VALIDATION_ERROR", "Khoảng ngày không hợp lệ.");
        }
        if (!actor.managesClub() && !actor.has("PAYMENTS_CONFIRM")) {
            long owner = ownMember(actor);
            if (member != null && member != owner) {
                throw notFound();
            }
            member = owner;
        }
        return new Filter(member, dateBoundary(from), dateBoundary(to == null ? null : to.plusDays(1)), type,
                status, method);
    }

    private void authorize(String memberId, PhaseActor actor) {
        if (!actor.managesClub() && !actor.has("PAYMENTS_CONFIRM")
                && (memberId == null || !memberId.equals(Long.toString(ownMember(actor))))) {
            throw notFound();
        }
    }

    private long ownMember(PhaseActor actor) {
        return db.sql("SELECT id FROM members WHERE user_id=:id").param("id", actor.userId())
                .query(Long.class).optional().orElseThrow(FinanceQueries::notFound);
    }

    private PaymentSummary mapPayment(ResultSet row, int index) throws SQLException {
        Timestamp time = row.getTimestamp("confirmed_at");
        return new PaymentSummary(row.getString("id"), row.getString("invoice_id"), row.getString("member_id"),
                row.getString("revenue_category"), row.getBigDecimal("amount").toPlainString(), row.getString("method"),
                row.getString("status"), time == null ? null : time.toInstant(), row.getString("reference"));
    }

    private DebtSummary mapDebt(ResultSet row, int index) throws SQLException {
        String status = row.getString("status");
        String balance = "VOID".equals(status) ? "0"
                : row.getBigDecimal("total_amount").subtract(row.getBigDecimal("paid")).toPlainString();
        return new DebtSummary(row.getString("id"), row.getString("invoice_id"), row.getString("member_id"),
                balance, status, row.getObject("due_on", LocalDate.class));
    }

    private static Timestamp dateBoundary(LocalDate day) {
        return day == null ? null : Timestamp.from(day.atStartOfDay(ClubHours.ZONE).toInstant());
    }

    private static ApiException notFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "Không tìm thấy giao dịch.");
    }

    record PaymentSummary(String id, String invoiceId, String memberId, String type, String amountVnd,
                          String method, String status, Instant confirmedAt, String reference) {}

    record DebtSummary(String id, String invoiceId, String memberId, String balanceVnd, String status, LocalDate dueOn) {}

    private record Filter(Long member, Timestamp from, Timestamp to, String type, String status, String method) {
        JdbcClient.StatementSpec bind(JdbcClient.StatementSpec sql) {
            return sql.param("member", member).param("from", from).param("to", to).param("type", type)
                    .param("status", status).param("method", method);
        }
    }
}
