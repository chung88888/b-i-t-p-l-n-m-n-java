package com.gymmanagement.finance;

import static com.gymmanagement.common.SqlWrite.insert;

import com.gymmanagement.commerce.food.FoodSettlement;
import com.gymmanagement.commerce.retail.RetailSettlement;
import com.gymmanagement.common.ApiException;
import com.gymmanagement.common.PhaseActor;
import com.gymmanagement.membership.MembershipService;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.HexFormat;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class PaymentService {

    private final JdbcClient db;
    private final InvoiceStore invoices;
    private final MembershipService memberships;
    private final Clock clock;
    private final RetailSettlement retail;
    private final FoodSettlement food;

    PaymentService(JdbcClient db, InvoiceStore invoices, MembershipService memberships, Clock clock,
                   RetailSettlement retail, FoodSettlement food) {
        this.db = db;
        this.invoices = invoices;
        this.memberships = memberships;
        this.clock = clock;
        this.retail = retail;
        this.food = food;
    }

    @Transactional
    public PaymentResult confirm(long invoiceId, String key, String amountText, Method method,
                                 String suppliedReference, PhaseActor actor) {
        if (key == null || !key.matches("[A-Za-z0-9][A-Za-z0-9_.:-]{7,127}")) {
            throw invalid("Idempotency-Key phải gồm từ 8 đến 128 ký tự ASCII hợp lệ.");
        }
        String reference = suppliedReference == null || suppliedReference.isBlank() ? null : suppliedReference.strip();
        if (method == Method.BANK_TRANSFER && reference == null) {
            throw invalid("Chuyển khoản cần nhập mã tham chiếu.");
        }
        BigDecimal amount = new BigDecimal(amountText);
        String fingerprint = fingerprint(amount.toPlainString(), method, reference);
        Source source = db.sql("""
                SELECT i.id,t.membership_id,m.predecessor_id,t.type,i.order_id,i.food_order_id
                FROM invoices i LEFT JOIN membership_transactions t ON t.id=i.membership_transaction_id
                LEFT JOIN member_memberships m ON m.id=t.membership_id WHERE i.id=:id
                """).param("id", invoiceId).query((row, index) -> new Source(row.getObject(2, Long.class),
                        row.getObject(3, Long.class), row.getString(4),
                        row.getObject(5, Long.class), row.getObject(6, Long.class))).optional().orElseThrow(InvoiceStore::notFound);
        if (source.membership() != null) {
            memberships.lockSettlement(source.membership(), source.predecessor());
        }
        db.sql("SELECT id FROM invoices WHERE id=:id FOR UPDATE")
                .param("id", invoiceId).query(Long.class).optional().orElseThrow(InvoiceStore::notFound);
        var invoice = invoices.get(invoiceId);
        var prior = db.sql("""
                SELECT id,amount,method,status,confirmed_at,request_fingerprint FROM payments
                WHERE invoice_id=:invoice AND idempotency_key=:key
                """).param("invoice", invoiceId).param("key", key).query((row, index) ->
                new Existing(row.getLong(1), row.getBigDecimal(2), row.getString(3), row.getString(4),
                        row.getTimestamp(5) == null ? null : row.getTimestamp(5).toInstant(), row.getString(6))).optional();
        if (prior.isPresent()) {
            Existing payment = prior.get();
            if (!fingerprint.equals(payment.fingerprint())) {
                throw conflict("IDEMPOTENCY_CONFLICT", "Khóa yêu cầu đã dùng với thông tin thanh toán khác.");
            }
            return new PaymentResult(Long.toString(payment.id()), invoice.id(), payment.amount().toPlainString(),
                    payment.method(), payment.status(), payment.confirmedAt(), invoice.status(), invoice.balanceVnd());
        }
        if (!"OPEN".equals(invoice.status()) && !"PARTIALLY_PAID".equals(invoice.status())) {
            throw conflict("ILLEGAL_TRANSITION", "Hóa đơn không còn chờ thanh toán.");
        }
        if (source.membership() != null) {
            memberships.requirePendingSettlement(source.membership());
        }
        BigDecimal balance = new BigDecimal(invoice.balanceVnd());
        if (amount.compareTo(balance) > 0) {
            throw conflict("PAYMENT_EXCEEDS_BALANCE", "Số tiền thu vượt số dư hóa đơn.");
        }
        boolean settled = amount.compareTo(balance) == 0;
        if (!settled && (source.membership() == null || "UPGRADE".equals(source.type()))) {
            throw conflict("PAYMENT_FULL_AMOUNT_REQUIRED", "Hóa đơn này phải thanh toán đủ trong một lần.");
        }
        String invoiceStatus = settled ? "PAID" : "PARTIALLY_PAID";
        if (settled) {
            if (source.membership() != null) {
                memberships.activate(source.membership(), source.predecessor(), source.type());
            } else if (source.retailOrder() != null) {
                retail.settle(source.retailOrder(), actor.userId());
            } else if (source.foodOrder() != null) {
                food.settle(source.foodOrder(), actor.userId());
            }
        }
        Instant now = clock.instant().truncatedTo(java.time.temporal.ChronoUnit.MICROS);
        long id;
        try {
            id = insert(db.sql("""
                INSERT INTO payments (invoice_id,recorded_by_user_id,amount,method,status,confirmed_at,
                  idempotency_key,request_fingerprint,reference)
                VALUES (:invoice,:actor,:amount,:method,'CONFIRMED',:now,:key,:fingerprint,:reference)
                """).param("invoice", invoiceId).param("actor", actor.userId()).param("amount", amount)
                .param("method", method.name()).param("now", Timestamp.from(now)).param("key", key)
                .param("fingerprint", fingerprint).param("reference", reference));
        } catch (DuplicateKeyException duplicate) {
            if (method == Method.BANK_TRANSFER) {
                throw conflict("PAYMENT_REFERENCE_EXISTS", "Mã giao dịch chuyển khoản đã được xác nhận.");
            }
            throw duplicate;
        }
        db.sql("UPDATE invoices SET status=:status WHERE id=:id").param("status", invoiceStatus)
                .param("id", invoiceId).update();
        if (source.membership() != null) {
            db.sql("""
                    INSERT INTO debts (invoice_id,status) VALUES (:invoice,:status)
                    ON DUPLICATE KEY UPDATE status=:status
                    """).param("invoice", invoiceId).param("status", settled ? "SETTLED" : "OPEN").update();
        }
        db.sql("""
                INSERT INTO audit_logs(actor_user_id,action,object_type,object_id,outcome)
                VALUES (:actor,'PAYMENT_CONFIRMED','PAYMENT',:id,'SUCCESS')
                """).param("actor", actor.userId()).param("id", id).update();
        return new PaymentResult(Long.toString(id), invoice.id(), amount.toPlainString(), method.name(), "CONFIRMED",
                now, invoiceStatus, balance.subtract(amount).toPlainString());
    }

    private static String fingerprint(String amount, Method method, String reference) {
        try {
            byte[] data = (amount + '\n' + method.name() + '\n' + (reference == null ? "" : reference))
                    .getBytes(StandardCharsets.UTF_8);
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(data));
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    private static ApiException conflict(String code, String message) {
        return new ApiException(HttpStatus.CONFLICT, code, message);
    }

    private static ApiException invalid(String message) {
        return new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "VALIDATION_ERROR", message);
    }

    enum Method { CASH, BANK_TRANSFER }

    private record Source(Long membership, Long predecessor, String type, Long retailOrder, Long foodOrder) {}

    private record Existing(long id, BigDecimal amount, String method, String status, Instant confirmedAt,
                            String fingerprint) {}

    record PaymentResult(String id, String invoiceId, String amountVnd, String method, String status,
                         Instant confirmedAt, String invoiceStatus, String balanceVnd) {}
}
