package com.gymmanagement.membership;

import static com.gymmanagement.common.SqlWrite.insert;
import static com.gymmanagement.membership.EntitlementService.conflict;

import com.gymmanagement.common.ApiException;
import com.gymmanagement.common.PageResponse;
import com.gymmanagement.common.PhaseActor;
import com.gymmanagement.finance.InvoiceStore;
import com.gymmanagement.membership.MembershipDtos.*;
import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class MembershipService {

    private static final String MEMBERSHIP_SELECT = """
            SELECT m.*,
                (SELECT COUNT(*) FROM pt_sessions s WHERE s.membership_id=m.id AND s.status='COMPLETED') used,
                (SELECT COUNT(*) FROM pt_sessions s WHERE s.membership_id=m.id AND s.status='CONFIRMED') reserved,
                EXISTS(SELECT 1 FROM membership_freezes f WHERE f.membership_id=m.id
                    AND f.starts_on<=:today AND COALESCE(f.resumed_on,f.ends_on_exclusive)>:today) frozen_today
            FROM member_memberships m
            """;

    private final JdbcClient db;
    private final Clock clock;
    private final PlanStore plans;
    private final InvoiceStore invoices;

    MembershipService(JdbcClient db, Clock clock, PlanStore plans, InvoiceStore invoices) {
        this.db = db;
        this.clock = clock;
        this.plans = plans;
        this.invoices = invoices;
    }

    PageResponse<Membership> list(long member, PhaseActor actor, int page, int size) {
        int offset = PageResponse.offset(page, size);
        authorize(member, actor, true);
        long total = db.sql("SELECT COUNT(*) FROM member_memberships WHERE member_id=:member")
                .param("member", member).query(Long.class).single();
        boolean includeInvoice = canViewInvoice(member, actor);
        var memberships = db.sql(MEMBERSHIP_SELECT + " WHERE m.member_id=:member ORDER BY m.starts_on DESC,m.id DESC LIMIT :size OFFSET :offset")
                .param("today", today()).param("member", member).param("size", size).param("offset", offset)
                .query(this::map).list().stream().map(row -> dto(row, includeInvoice)).toList();
        return PageResponse.of(memberships, page, size, total);
    }

    Membership read(long id, PhaseActor actor) {
        Row row = row(id);
        authorize(row.member(), actor, false);
        return dto(row, canViewInvoice(row.member(), actor));
    }

    PageResponse<History> history(long id, PhaseActor actor, int page, int size) {
        int offset = PageResponse.offset(page, size);
        Row row = row(id);
        authorize(row.member(), actor, false);
        long total = db.sql("""
                SELECT COUNT(*) FROM membership_transactions
                WHERE membership_id=:id OR related_membership_id=:id
                """).param("id", id).query(Long.class).single();
        var records = db.sql("""
                SELECT id, type, related_membership_id, effective_on, reason, created_at FROM membership_transactions
                WHERE membership_id=:id OR related_membership_id=:id
                ORDER BY created_at DESC,id DESC LIMIT :size OFFSET :offset
                """).param("id", id).param("size", size).param("offset", offset)
                .query((rs, index) -> new History(rs.getString(1), rs.getString(2), rs.getString(3),
                        rs.getObject(4, LocalDate.class), rs.getString(5), rs.getTimestamp(6).toInstant())).list();
        return PageResponse.of(records, page, size, total);
    }

    PageResponse<Freeze> freezes(long id, PhaseActor actor, int page, int size) {
        int offset = PageResponse.offset(page, size);
        Row row = row(id);
        authorize(row.member(), actor, false);
        long total = db.sql("SELECT COUNT(*) FROM membership_freezes WHERE membership_id=:id")
                .param("id", id).query(Long.class).single();
        var entries = db.sql("""
                SELECT id,starts_on,ends_on_exclusive,resumed_on
                FROM membership_freezes WHERE membership_id=:id
                ORDER BY starts_on DESC,id DESC LIMIT :size OFFSET :offset
                """).param("id", id).param("size", size).param("offset", offset).query(this::mapFreeze).list();
        return PageResponse.of(entries, page, size, total);
    }

    @Transactional
    public PurchaseResult purchase(long member, Purchase input, PhaseActor actor) {
        authorize(member, actor, false);
        lockActiveMember(member);
        LocalDate start = input.requestedStartOn() == null ? today() : input.requestedStartOn();
        if (start.isBefore(today()) || start.isAfter(today().plusYears(1))) {
            throw validation("Ngày bắt đầu phải từ hôm nay đến trong vòng một năm.");
        }
        return openPurchase(member, input.planId(), start, null, "PURCHASE", actor);
    }

    @Transactional
    public PurchaseResult renew(long id, Renewal input, PhaseActor actor) {
        Row row = lockForActor(id, actor);
        requirePaid(row);
        LocalDate start = row.end().isAfter(today()) ? row.end() : today();
        return openPurchase(row.member(), input.planId(), start, id, "RENEWAL", actor);
    }

    @Transactional
    public PurchaseResult upgrade(long id, Upgrade input, PhaseActor actor) {
        actor.requireOperator();
        Row row = lockForActor(id, actor);
        requireEffective(row);
        requireNoBookings(row, today(), row.end());
        long newPlan = input.targetPlanId();
        if (newPlan == row.plan()) {
            throw conflict("ILLEGAL_TRANSITION", "Chọn gói khác hoặc sử dụng gia hạn.");
        }
        return openPurchase(row.member(), newPlan, today(), id, "UPGRADE", actor);
    }

    @Transactional
    public Freeze freeze(long id, FreezeWrite input, PhaseActor actor) {
        actor.requireOperator();
        Row row = lockForActor(id, actor);
        requirePaid(row);
        long days = ChronoUnit.DAYS.between(input.startOn(), input.endOnExclusive());
        if (days < 1 || days > 365 || input.startOn().isBefore(today()) || input.startOn().isBefore(row.start())
                || !input.startOn().isBefore(row.end())) {
            throw validation("Khoảng bảo lưu phải bắt đầu trong kỳ gói và tối đa 365 ngày.");
        }
        boolean overlap = db.sql("""
                SELECT EXISTS(SELECT 1 FROM membership_freezes WHERE membership_id=:id
                  AND (starts_on=:start OR (starts_on<:end AND COALESCE(resumed_on,ends_on_exclusive)>:start)))
                """).param("id", id).param("start", input.startOn()).param("end", input.endOnExclusive())
                .query(Boolean.class).single();
        if (overlap) {
            throw conflict("ILLEGAL_TRANSITION", "Khoảng bảo lưu trùng lịch đã lưu.");
        }
        requireNoBookings(row, input.startOn(), input.endOnExclusive());
        LocalDate extendedEnd = row.end().plusDays(days);
        requireNoSamePlanOverlap(row.member(), row.plan(), row.start(), extendedEnd, row.id());
        long freeze = insert(db.sql("""
                INSERT INTO membership_freezes(membership_id,starts_on,ends_on_exclusive) VALUES (:id,:start,:end)
                """).param("id", id).param("start", input.startOn()).param("end", input.endOnExclusive()));
        updateEnd(id, extendedEnd);
        event(id, null, "FREEZE", input.startOn(), input.reason(), actor.userId(), Map.of("freezeId", Long.toString(freeze)));
        return new Freeze(Long.toString(freeze), input.startOn(), input.endOnExclusive(), null);
    }

    @Transactional
    public Freeze resume(long id, long freezeId, ResumeWrite input, PhaseActor actor) {
        actor.requireOperator();
        Row row = lockForActor(id, actor);
        requirePaid(row);
        Freeze freeze = db.sql("""
                SELECT id,starts_on,ends_on_exclusive,resumed_on FROM membership_freezes
                WHERE id=:freeze AND membership_id=:id FOR UPDATE
                """).param("freeze", freezeId).param("id", id).query(this::mapFreeze)
                .optional().orElseThrow(MembershipService::notFound);
        LocalDate resume = input.resumedOn();
        if (freeze.resumedOn() != null) {
            throw conflict("ILLEGAL_TRANSITION", "Bảo lưu đã được kết thúc.");
        }
        if (resume.isBefore(today()) || resume.isBefore(freeze.startOn()) || !resume.isBefore(freeze.endOnExclusive())) {
            throw validation("Ngày tiếp tục phải từ hôm nay và nằm trong khoảng bảo lưu.");
        }
        LocalDate newEnd = row.end().minusDays(ChronoUnit.DAYS.between(resume, freeze.endOnExclusive()));
        boolean strandsLaterFreeze = db.sql("""
                SELECT EXISTS(SELECT 1 FROM membership_freezes WHERE membership_id=:id AND id<>:freeze
                  AND starts_on>=:end AND COALESCE(resumed_on,ends_on_exclusive)>starts_on)
                """).param("id", id).param("freeze", freezeId).param("end", newEnd).query(Boolean.class).single();
        if (strandsLaterFreeze) {
            throw conflict("ILLEGAL_TRANSITION", "Kết thúc sớm sẽ làm một kỳ bảo lưu khác nằm ngoài kỳ gói.");
        }
        requireNoBookings(row, newEnd, row.end());
        db.sql("UPDATE membership_freezes SET resumed_on=:date WHERE id=:id")
                .param("date", resume).param("id", freezeId).update();
        updateEnd(id, newEnd);
        event(id, null, "UNFREEZE", resume, input.reason(), actor.userId(), Map.of("freezeId", Long.toString(freezeId)));
        return new Freeze(freeze.id(), freeze.startOn(), freeze.endOnExclusive(), resume);
    }

    @Transactional
    public Membership transfer(long id, Transfer input, PhaseActor actor) {
        actor.requireOperator();
        long other = input.targetMemberId();
        long owner = owner(id);
        if (other == owner) {
            throw validation("Chọn hội viên khác để chuyển nhượng.");
        }
        lockActiveMember(Math.min(owner, other));
        lockActiveMember(Math.max(owner, other));
        lockRow(id);
        Row row = row(id);
        requireEffective(row);
        requireNoBookings(row, today(), row.end());
        boolean pendingSuccessor = db.sql("""
                SELECT EXISTS(SELECT 1 FROM member_memberships
                    WHERE predecessor_id=:id AND status='PENDING_PAYMENT')
                """).param("id", id).query(Boolean.class).single();
        if (pendingSuccessor) {
            throw conflict("ILLEGAL_TRANSITION", "Cần xử lý giao dịch gia hạn hoặc nâng cấp đang chờ trước khi chuyển nhượng.");
        }
        boolean hasFutureFreeze = db.sql("""
                SELECT EXISTS(SELECT 1 FROM membership_freezes
                    WHERE membership_id=:id AND COALESCE(resumed_on,ends_on_exclusive)>:today)
                """).param("id", id).param("today", today()).query(Boolean.class).single();
        if (hasFutureFreeze) {
            throw conflict("ILLEGAL_TRANSITION", "Kết thúc bảo lưu trước khi chuyển nhượng.");
        }
        requireNoSamePlanOverlap(other, row.plan(), today(), row.end(), 0);
        Integer remainder = row.limit() == null ? null : Math.max(0, row.limit() - row.used());
        long transferred = createMembership(other, row.plan(), id, today(), row.end(),
                "ACTIVE", remainder, row.snapshot());
        close(id, "TRANSFERRED", today());
        event(id, transferred, "TRANSFER", today(), input.reason(), actor.userId(), Map.of());
        return dto(row(transferred), true);
    }

    @Transactional
    public Membership cancel(long id, Cancel input, PhaseActor actor) {
        actor.requireOperator();
        long owner = owner(id);
        lockMember(owner);
        lockRow(id);
        Row row = row(id);
        if (!"PENDING_PAYMENT".equals(row.status())) {
            throw conflict("ILLEGAL_TRANSITION", "Chỉ hủy đăng ký chưa thanh toán.");
        }
        long invoice = Long.parseLong(invoices.forMembership(id).orElseThrow(MembershipService::notFound).id());
        invoices.voidUnpaid(invoice);
        close(id, "CANCELLED", row.start());
        event(id, null, "CANCEL", today(), input.reason(), actor.userId(), Map.of());
        return dto(row(id), canViewInvoice(owner, actor));
    }

    /** Locks settlement resources in the global order. The payment service locks the invoice next. */
    public void lockSettlement(long membership, Long predecessor) {
        long owner = owner(membership);
        lockMember(owner);
        if (predecessor != null && predecessor < membership) {
            lockRow(predecessor);
        }
        lockRow(membership);
        if (predecessor != null && predecessor > membership) {
            lockRow(predecessor);
        }
    }

    public void requirePendingSettlement(long membership) {
        Row row = row(membership);
        if (!"PENDING_PAYMENT".equals(row.status())) {
            throw conflict("ILLEGAL_TRANSITION", "Đăng ký không còn ở trạng thái chờ thanh toán.");
        }
        assertActiveMember(row.member());
    }

    public void activate(long membership, Long predecessor, String type) {
        Row row = row(membership);
        LocalDate start = row.start().isAfter(today()) ? row.start() : today();
        if ("RENEWAL".equals(type)) {
            if (predecessor == null) {
                throw new IllegalStateException("Renewal has no predecessor");
            }
            Row previous = row(predecessor);
            requirePaid(previous);
            start = previous.end().isAfter(today()) ? previous.end() : today();
        } else if ("UPGRADE".equals(type)) {
            if (predecessor == null) {
                throw new IllegalStateException("Upgrade has no predecessor");
            }
            Row previous = row(predecessor);
            requireEffective(previous);
            requireNoBookings(previous, today(), previous.end());
            close(previous.id(), "SUPERSEDED", today());
            start = today();
        }
        PlanSnapshot snapshot = plans.snapshot(row.snapshot());
        if ("UPGRADE".equals(type)) {
            requireNoSamePlanOverlap(row.member(), row.plan(), start, snapshot.endDate(start), row.id());
        } else {
            start = firstAvailableStart(row, snapshot, start);
        }
        LocalDate end = snapshot.endDate(start);
        db.sql("""
                UPDATE member_memberships SET status='ACTIVE',starts_on=:start,ends_on_exclusive=:end WHERE id=:id
                """).param("id", membership).param("start", start).param("end", end).update();
    }

    private PurchaseResult openPurchase(long member, long planId, LocalDate start, Long predecessor, String type,
                                        PhaseActor actor) {
        Plan plan = plans.forPurchase(planId);
        boolean pending = db.sql("""
                SELECT EXISTS(SELECT 1 FROM member_memberships
                    WHERE member_id=:member AND status='PENDING_PAYMENT'
                      AND (plan_id=:plan OR predecessor_id=:predecessor))
                """).param("member", member).param("plan", planId).param("predecessor", predecessor)
                .query(Boolean.class).single();
        if (pending) {
            throw conflict("ILLEGAL_TRANSITION", "Đã có đăng ký chờ thanh toán.");
        }
        PlanSnapshot snapshot = plan.snapshot();
        LocalDate end = snapshot.endDate(start);
        requireNoSamePlanOverlap(member, planId, start, end, 0);
        long id = createMembership(member, planId, predecessor, start, end, "PENDING_PAYMENT", snapshot.ptSessions(),
                plans.writeJson(snapshot));
        long transaction = event(id, predecessor, type, start, null, actor.userId(), Map.of());
        String category = snapshot.serviceCodes().contains(ServiceCode.PT) ? "PT" : "MEMBERSHIP";
        var invoice = invoices.open(transaction, category, new BigDecimal(snapshot.priceVnd()), clock.instant(), start);
        return new PurchaseResult(dto(row(id), false), invoice);
    }

    private long createMembership(long member, long plan, Long previous, LocalDate start, LocalDate end,
                                  String status, Integer limit, String snapshot) {
        return insert(db.sql("""
                INSERT INTO member_memberships (member_id,plan_id,predecessor_id,starts_on,ends_on_exclusive,
                    status,session_limit,plan_snapshot)
                VALUES (:member,:plan,:previous,:start,:end,:status,:limit,:snapshot)
                """).param("member", member).param("plan", plan).param("previous", previous)
                .param("start", start).param("end", end).param("status", status).param("limit", limit)
                .param("snapshot", snapshot));
    }

    private long event(long membership, Long related, String type, LocalDate date, String reason, long actor,
                       Map<String, String> payload) {
        return insert(db.sql("""
                INSERT INTO membership_transactions (membership_id,related_membership_id,actor_id,type,
                    effective_on,reason,event_payload) VALUES (:id,:related,:actor,:type,:date,:reason,:payload)
                """).param("id", membership).param("related", related).param("actor", actor).param("type", type)
                .param("date", date).param("reason", reason).param("payload", plans.writeJson(payload)));
    }

    private LocalDate firstAvailableStart(Row row, PlanSnapshot snapshot, LocalDate start) {
        var periods = db.sql("""
                SELECT starts_on,ends_on_exclusive FROM member_memberships
                WHERE member_id=:member AND plan_id=:plan AND id<>:id
                    AND status='ACTIVE' AND ends_on_exclusive>:start
                ORDER BY starts_on,id
                """).param("member", row.member()).param("plan", row.plan()).param("id", row.id())
                .param("start", start).query((rs, index) -> new Period(rs.getObject(1, LocalDate.class),
                        rs.getObject(2, LocalDate.class))).list();
        for (Period period : periods) {
            if (!period.start().isBefore(snapshot.endDate(start))) {
                break;
            }
            if (period.end().isAfter(start)) {
                start = period.end();
            }
        }
        return start;
    }

    private void requireNoSamePlanOverlap(long member, long plan, LocalDate start, LocalDate end, long except) {
        boolean overlap = db.sql("""
                SELECT EXISTS(SELECT 1 FROM member_memberships WHERE member_id=:member AND plan_id=:plan
                    AND id<>:except AND status IN ('ACTIVE','PENDING_PAYMENT') AND starts_on<:end AND ends_on_exclusive>:start)
                """).param("member", member).param("plan", plan).param("except", except)
                .param("start", start).param("end", end).query(Boolean.class).single();
        if (overlap) {
            throw conflict("ILLEGAL_TRANSITION", "Hội viên đã có gói này trong khoảng thời gian trùng.");
        }
    }

    private void requireNoBookings(Row row, LocalDate first, LocalDate end) {
        Timestamp from = Timestamp.from(first.atStartOfDay(ClubHours.ZONE).toInstant());
        Timestamp to = Timestamp.from(end.atStartOfDay(ClubHours.ZONE).toInstant());
        boolean booked = db.sql("""
                SELECT EXISTS(SELECT 1 FROM pt_sessions WHERE membership_id=:id AND status='CONFIRMED'
                    AND starts_at<:end AND ends_at>:start)
                OR EXISTS(SELECT 1 FROM class_bookings cb JOIN classes c ON c.id=cb.class_id
                    WHERE cb.membership_id=:id AND cb.status='CONFIRMED' AND c.status='SCHEDULED'
                    AND c.starts_at<:end AND c.ends_at>:start)
                """).param("id", row.id()).param("start", from).param("end", to).query(Boolean.class).single();
        if (booked) {
            throw conflict("SLOT_CONFLICT", "Có lịch tập đang xác nhận trong khoảng bị ảnh hưởng. Hãy xử lý lịch trước.");
        }
    }

    private Row lockForActor(long id, PhaseActor actor) {
        long owner = owner(id);
        authorize(owner, actor, false);
        lockActiveMember(owner);
        lockRow(id);
        return row(id);
    }

    private void lockActiveMember(long member) {
        lockMember(member);
        assertActiveMember(member);
    }

    private void lockMember(long member) {
        db.sql("SELECT id FROM members WHERE id=:id FOR UPDATE").param("id", member).query(Long.class).optional()
                .orElseThrow(MembershipService::notFound);
    }

    private void assertActiveMember(long member) {
        String status = db.sql("SELECT status FROM members WHERE id=:id").param("id", member).query(String.class).single();
        if (!"ACTIVE".equals(status)) {
            throw conflict("MEMBER_INACTIVE", "Hội viên đang ngừng hoạt động.");
        }
    }

    private void lockRow(long memberMembership) {
        db.sql("SELECT id FROM member_memberships WHERE id=:id FOR UPDATE").param("id", memberMembership)
                .query(Long.class).optional().orElseThrow(MembershipService::notFound);
    }

    private long owner(long id) {
        return db.sql("SELECT member_id FROM member_memberships WHERE id=:id").param("id", id)
                .query(Long.class).optional().orElseThrow(MembershipService::notFound);
    }

    private void authorize(long member, PhaseActor actor, boolean trainerAllowed) {
        if (actor.isOperator()) {
            db.sql("SELECT id FROM members WHERE id=:id").param("id", member).query(Long.class).optional()
                    .orElseThrow(MembershipService::notFound);
            return;
        }
        if (owns(member, actor)) {
            return;
        }
        boolean assigned = trainerAllowed && actor.has("ROLE_TRAINER") && db.sql("""
                SELECT EXISTS(SELECT 1 FROM trainer_assignments a JOIN trainers t ON t.id=a.trainer_id
                    WHERE a.member_id=:id AND t.user_id=:actor AND t.status='ACTIVE'
                      AND a.starts_on<=:today AND (a.ends_on IS NULL OR a.ends_on>=:today))
                """).param("id", member).param("actor", actor.userId()).param("today", today()).query(Boolean.class).single();
        if (!assigned) {
            throw notFound();
        }
    }

    private boolean canViewInvoice(long member, PhaseActor actor) {
        return actor.managesClub() || actor.has("PAYMENTS_CONFIRM") || owns(member, actor);
    }

    private boolean owns(long member, PhaseActor actor) {
        return actor.has("ROLE_MEMBER") && db.sql("""
                SELECT EXISTS(SELECT 1 FROM members WHERE id=:id AND user_id=:actor)
                """).param("id", member).param("actor", actor.userId()).query(Boolean.class).single();
    }

    private Row row(long id) {
        return db.sql(MEMBERSHIP_SELECT + " WHERE m.id=:id").param("today", today()).param("id", id)
                .query(this::map).optional().orElseThrow(MembershipService::notFound);
    }

    private Row map(ResultSet rs, int index) throws SQLException {
        return new Row(rs.getLong("id"), rs.getLong("member_id"), rs.getLong("plan_id"),
                rs.getObject("starts_on", LocalDate.class), rs.getObject("ends_on_exclusive", LocalDate.class),
                rs.getString("status"), rs.getObject("session_limit", Integer.class), rs.getInt("used"),
                rs.getInt("reserved"), rs.getBoolean("frozen_today"), rs.getString("plan_snapshot"));
    }

    private Freeze mapFreeze(ResultSet rs, int index) throws SQLException {
        return new Freeze(rs.getString("id"), rs.getObject("starts_on", LocalDate.class),
                rs.getObject("ends_on_exclusive", LocalDate.class), rs.getObject("resumed_on", LocalDate.class));
    }

    private Membership dto(Row row, boolean includeInvoice) {
        PlanSnapshot snapshot = plans.snapshot(row.snapshot());
        String status = switch (row.status()) {
            case "ACTIVE" -> !today().isBefore(row.end()) ? "EXPIRED" : row.frozen() ? "FROZEN" : "ACTIVE";
            case "SUPERSEDED", "TRANSFERRED" -> "CLOSED";
            default -> row.status();
        };
        boolean pending = "PENDING_PAYMENT".equals(row.status());
        var invoice = includeInvoice || pending ? invoices.forMembership(row.id()).orElse(null) : null;
        boolean canCancelUnpaid = pending && invoice != null && "OPEN".equals(invoice.status());
        return new Membership(Long.toString(row.id()), Long.toString(row.member()), Long.toString(row.plan()),
                snapshot.name(), status, row.start(), row.end(),
                row.limit() == null ? null : Math.max(0, row.limit() - row.used()), row.reserved(),
                snapshot.serviceCodes(), includeInvoice ? invoice : null, canCancelUnpaid);
    }

    private void requirePaid(Row row) {
        if (!"ACTIVE".equals(row.status())) {
            throw conflict("ILLEGAL_TRANSITION", "Gói chưa thanh toán hoặc đã đóng.");
        }
    }

    private void requireEffective(Row row) {
        requirePaid(row);
        if (today().isBefore(row.start()) || !today().isBefore(row.end()) || row.frozen()) {
            throw conflict("ILLEGAL_TRANSITION", "Gói phải đang có hiệu lực để thực hiện thao tác.");
        }
    }

    private void close(long id, String status, LocalDate end) {
        db.sql("UPDATE member_memberships SET status=:status,ends_on_exclusive=:end WHERE id=:id")
                .param("id", id).param("status", status).param("end", end).update();
    }

    private void updateEnd(long id, LocalDate end) {
        db.sql("UPDATE member_memberships SET ends_on_exclusive=:end WHERE id=:id")
                .param("id", id).param("end", end).update();
    }

    private LocalDate today() {
        return LocalDate.now(clock.withZone(ClubHours.ZONE));
    }

    private static ApiException validation(String message) {
        return new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "VALIDATION_ERROR", message);
    }

    private static ApiException notFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "Không tìm thấy hội viên hoặc gói đã đăng ký.");
    }

    private record Period(LocalDate start, LocalDate end) {}

    private record Row(long id, long member, long plan, LocalDate start, LocalDate end, String status,
                       Integer limit, int used, int reserved, boolean frozen, String snapshot) {}
}
