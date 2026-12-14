package com.gymmanagement.memberportal;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.gymmanagement.members.MemberDirectory;
import com.gymmanagement.membership.ClubHours;
import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class MemberDashboard {

    private final JdbcClient db;
    private final ObjectMapper json;
    private final Clock clock;

    MemberDashboard(JdbcClient db, ObjectMapper json, Clock clock) {
        this.db = db;
        this.json = json;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public Overview overview(long userId) {
        Member member = db.sql("SELECT id,code,full_name FROM members WHERE user_id=:user AND status='ACTIVE'")
            .param("user", userId).query((row, index) ->
                new Member(row.getLong("id"), row.getString("code"), row.getString("full_name")))
            .optional().orElseThrow(MemberDirectory::notFound);
        Instant now = clock.instant();
        LocalDate today = now.atZone(ClubHours.ZONE).toLocalDate();
        var visits = visits(member.id(), today, now);
        return new Overview(Long.toString(member.id()), member.code(), member.fullName(),
            memberships(member.id(), today), upcoming(member.id(), now), latestFoodOrder(member.id()),
            visits.lastCheckinAt(), visits.countThisMonth(), unread(userId), outstanding(member.id()));
    }

    private List<Membership> memberships(long memberId, LocalDate today) {
        return db.sql("""
            SELECT m.id,m.plan_snapshot,p.name,m.status,m.starts_on,m.ends_on_exclusive,m.session_limit,
                (SELECT COUNT(*) FROM pt_sessions t WHERE t.membership_id=m.id AND t.status='COMPLETED') AS used,
                (SELECT COUNT(*) FROM pt_sessions t WHERE t.membership_id=m.id AND t.status='CONFIRMED') AS held,
                EXISTS(SELECT 1 FROM membership_freezes f WHERE f.membership_id=m.id
                    AND f.starts_on<=:today AND COALESCE(f.resumed_on,f.ends_on_exclusive)>:today) AS frozen
            FROM member_memberships m JOIN membership_plans p ON p.id=m.plan_id
            WHERE m.member_id=:member
              AND (m.status='PENDING_PAYMENT' OR (m.status='ACTIVE' AND m.ends_on_exclusive>:today))
            ORDER BY CASE WHEN m.status='ACTIVE' AND m.starts_on<=:today THEN 0
                       WHEN m.status='ACTIVE' THEN 1 ELSE 2 END,
              m.starts_on, m.ends_on_exclusive, m.id DESC LIMIT 6
            """).param("member", memberId).param("today", today)
            .query((row, index) -> {
                var start = row.getObject("starts_on", LocalDate.class);
                var state = row.getString("status");
                if ("ACTIVE".equals(state)) {
                    state = start.isAfter(today) ? "SCHEDULED" : row.getBoolean("frozen") ? "FROZEN" : "ACTIVE";
                }
                Integer limit = row.getObject("session_limit", Integer.class);
                Integer remaining = limit == null ? null : Math.max(0, limit - row.getInt("used"));
                return new Membership(row.getString("id"), planName(row.getString("plan_snapshot"), row.getString("name")),
                    state, start, row.getObject("ends_on_exclusive", LocalDate.class), remaining, row.getInt("held"));
            }).list();
    }

    private List<UpcomingBooking> upcoming(long memberId, Instant now) {
        return db.sql("""
            SELECT * FROM (
                SELECT b.id,c.id AS class_id,'CLASS' AS kind,c.name AS title,t.full_name AS trainer_name,
                     r.name AS room_name,c.starts_at
                FROM class_bookings b JOIN classes c ON c.id=b.class_id JOIN trainers t ON t.id=c.trainer_id
                    LEFT JOIN rooms r ON r.id=c.room_id
                WHERE b.member_id=:member AND b.status='CONFIRMED' AND c.status='SCHEDULED' AND c.starts_at>=:now
                UNION ALL
                SELECT s.id,NULL,'PT','Huấn luyện cá nhân',t.full_name,r.name,s.starts_at
                FROM pt_sessions s JOIN trainers t ON t.id=s.trainer_id LEFT JOIN rooms r ON r.id=s.room_id
                WHERE s.member_id=:member AND s.status='CONFIRMED' AND s.starts_at>=:now
            ) AS scheduled
            ORDER BY starts_at,kind,id LIMIT 4
            """).param("member", memberId).param("now", utc(now))
            .query((row, index) -> new UpcomingBooking(row.getString("id"), row.getString("class_id"),
                row.getString("kind"), row.getString("title"), row.getString("trainer_name"),
                row.getString("room_name"), instant(row, "starts_at"))).list();
    }

    private RecentFoodOrder latestFoodOrder(long memberId) {
        return db.sql("""
            SELECT id,order_no,status,pickup_at FROM food_orders
            WHERE member_id=:member ORDER BY created_at DESC,id DESC LIMIT 1
            """).param("member", memberId)
            .query((row, index) -> new RecentFoodOrder(row.getString("id"), row.getString("order_no"),
                row.getString("status"), instant(row, "pickup_at"))).optional().orElse(null);
    }

    private Checkins visits(long memberId, LocalDate today, Instant now) {
        Instant monthStart = today.withDayOfMonth(1).atStartOfDay(ClubHours.ZONE).toInstant();
        return db.sql("""
            SELECT MAX(checked_in_at) AS last_checkin,
                COUNT(CASE WHEN checked_in_at>=:monthStart THEN 1 END) AS month_count
            FROM checkins WHERE member_id=:member AND checked_in_at<=:now
            """).param("member", memberId).param("monthStart", utc(monthStart)).param("now", utc(now))
            .query((row, index) -> new Checkins(instant(row, "last_checkin"), row.getLong("month_count"))).single();
    }

    private long unread(long userId) {
        return db.sql("SELECT COUNT(*) FROM notifications WHERE recipient_user_id=:user AND read_at IS NULL")
            .param("user", userId).query(Long.class).single();
    }

    private String outstanding(long memberId) {
        BigDecimal balance = db.sql("""
            SELECT COALESCE(SUM(GREATEST(i.total_amount-COALESCE((
                SELECT SUM(p.amount) FROM payments p WHERE p.invoice_id=i.id AND p.status='CONFIRMED'
            ),0),0)),0)
            FROM invoices i
            LEFT JOIN membership_transactions t ON t.id=i.membership_transaction_id
            LEFT JOIN member_memberships m ON m.id=t.membership_id
            LEFT JOIN orders o ON o.id=i.order_id
            LEFT JOIN food_orders f ON f.id=i.food_order_id
            WHERE i.status IN ('OPEN','PARTIALLY_PAID')
              AND COALESCE(m.member_id,o.member_id,f.member_id)=:member
            """).param("member", memberId).query(BigDecimal.class).single();
        return balance.toPlainString();
    }

    private String planName(String snapshot, String fallback) {
        try {
            return json.readTree(snapshot).path("name").asText(fallback);
        } catch (JsonProcessingException malformed) {
            throw new IllegalStateException("Không đọc được tên gói tập từ dữ liệu đã lưu.");
        }
    }

    private static Instant instant(ResultSet row, String column) throws SQLException {
        LocalDateTime value = row.getObject(column, LocalDateTime.class);
        return value == null ? null : value.toInstant(ZoneOffset.UTC);
    }

    private static LocalDateTime utc(Instant instant) {
        return LocalDateTime.ofInstant(instant, ZoneOffset.UTC);
    }

    record Overview(String memberId, String memberCode, String fullName, List<Membership> memberships,
                    List<UpcomingBooking> upcomingBookings, RecentFoodOrder recentFoodOrder,
                    Instant lastCheckinAt, long checkinsThisMonth, long unreadNotifications, String outstandingVnd) {}
    record Membership(String id, String planName, String status, LocalDate startsOn, LocalDate endsOnExclusive,
                      Integer remainingPtSessions, int reservedPtSessions) {}
    record UpcomingBooking(String id, String classId, String kind, String title, String trainerName,
                           String roomName, Instant startAt) {}
    record RecentFoodOrder(String id, String code, String status, Instant pickupAt) {}
    private record Member(long id, String code, String fullName) {}
    private record Checkins(Instant lastCheckinAt, long countThisMonth) {}
}
