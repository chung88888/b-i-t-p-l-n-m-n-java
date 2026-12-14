package com.gymmanagement.reporting;

import com.gymmanagement.common.ApiException;
import com.gymmanagement.common.PhaseActor;
import com.gymmanagement.membership.ClubHours;
import com.gymmanagement.reporting.ReportDtos.*;
import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class ReportService {

    private static final String EFFECTIVE = """
            m.status='ACTIVE' AND m.starts_on<=:today AND m.ends_on_exclusive>:today
            AND NOT EXISTS (SELECT 1 FROM membership_freezes f WHERE f.membership_id=m.id
                    AND f.starts_on<=:today AND COALESCE(f.resumed_on,f.ends_on_exclusive)>:today)
            """;

    private final JdbcClient db;
    private final Clock clock;

    ReportService(JdbcClient db, Clock clock) {
        this.db = db;
        this.clock = clock;
    }

    Range range(LocalDate from, LocalDate to) {
        return Range.resolve(from, to, clock);
    }

    @Transactional(readOnly = true)
    public Revenue revenue(Range range, GroupBy group) {
        Map<String, Totals> series = new LinkedHashMap<>();
        for (String key : group.keys(range)) {
            series.put(key, new Totals());
        }
        Totals total = new Totals();
        var rows = range.times(db.sql("""
                SELECT DATE_FORMAT(DATE_ADD(p.confirmed_at, INTERVAL 7 HOUR), :format) bucket,
                       i.revenue_category, SUM(p.amount) revenue
                FROM payments p JOIN invoices i ON i.id=p.invoice_id
                WHERE p.status='CONFIRMED' AND p.confirmed_at>=:start AND p.confirmed_at<:stop
                GROUP BY bucket,i.revenue_category
                """)).param("format", group.sqlFormat()).query((rs, index) -> new RevenueRow(rs.getString("bucket"),
                        Category.valueOf(rs.getString("revenue_category")), rs.getBigDecimal("revenue"))).list();
        for (RevenueRow row : rows) {
            series.get(row.bucket()).add(row.category(), row.amount());
            total.add(row.category(), row.amount());
        }
        return new Revenue(range.from(), range.to(), group, total.all().toPlainString(), total.categories(),
                series.entrySet().stream().map(entry -> entry.getValue().point(entry.getKey())).toList());
    }

    @Transactional(readOnly = true)
    public Members members(Range range, GroupBy group) {
        LocalDate today = today();
        var counts = memberCounts(today);
        var cohorts = range.days(db.sql("""
                SELECT COUNT(*) eligible, SUM(CASE WHEN EXISTS(
                    SELECT 1
                    FROM member_memberships renewed
                    JOIN membership_transactions tx ON tx.membership_id=renewed.id AND tx.type='RENEWAL'
                    JOIN invoices iv ON iv.membership_transaction_id=tx.id AND iv.status='PAID'
                    WHERE renewed.predecessor_id=original.id
                ) THEN 1 ELSE 0 END) renewed
                FROM member_memberships original
                WHERE original.status='ACTIVE' AND original.ends_on_exclusive<=:today
                  AND original.ends_on_exclusive BETWEEN :firstDay AND :lastDay
                """)).param("today", today).query((rs, index) -> new RenewalCount(rs.getLong("eligible"),
                        rs.getLong("renewed"))).single();
        double ratio = cohorts.eligible() == 0 ? 0 : (double) cohorts.renewed() * 100 / cohorts.eligible();
        return new Members(newMembers(range, group), cohorts.renewed(), cohorts.eligible(), ratio,
                counts.active(), counts.expired());
    }

    List<TopItem> top(Range range, ItemType type, int limit) {
        if (limit < 1 || limit > 100) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "VALIDATION_ERROR", "Số mục xếp hạng phải từ 1 đến 100.");
        }
        String sql = switch (type) {
            case PRODUCT -> """
                    SELECT d.product_id id,COALESCE(p.name,MAX(d.product_name)) item_name,
                           SUM(d.quantity) qty, SUM(d.unit_price*d.quantity) revenue
                    FROM order_details d JOIN invoices i ON i.order_id=d.order_id AND i.status='PAID'
                    LEFT JOIN products p ON p.id=d.product_id
                    WHERE EXISTS (SELECT 1 FROM payments pay WHERE pay.invoice_id=i.id
                       AND pay.status='CONFIRMED' AND pay.confirmed_at>=:start AND pay.confirmed_at<:stop)
                    GROUP BY d.product_id,p.name
                    """;
            case FOOD -> """
                    SELECT d.food_item_id id,COALESCE(f.name,MAX(d.food_name)) item_name,
                           SUM(d.quantity) qty, SUM(d.unit_price*d.quantity) revenue
                    FROM food_order_details d JOIN invoices i ON i.food_order_id=d.food_order_id AND i.status='PAID'
                    LEFT JOIN food_items f ON f.id=d.food_item_id
                    WHERE EXISTS (SELECT 1 FROM payments pay WHERE pay.invoice_id=i.id
                       AND pay.status='CONFIRMED' AND pay.confirmed_at>=:start AND pay.confirmed_at<:stop)
                    GROUP BY d.food_item_id,f.name
                    """;
        };
        return range.times(db.sql(sql + " ORDER BY qty DESC,revenue DESC,id LIMIT :limit")).param("limit", limit)
                .query((rs, index) -> new TopItem(rs.getString("id"), rs.getString("item_name"),
                        rs.getLong("qty"), rs.getBigDecimal("revenue").toPlainString())).list();
    }

    @Transactional(readOnly = true)
    public List<Compensation> compensation(Range range, Long trainerId) {
        var trainers = range.times(db.sql("""
                SELECT t.id,t.full_name,
                  (SELECT COUNT(*) FROM pt_sessions pt WHERE pt.trainer_id=t.id AND pt.status='COMPLETED'
                    AND pt.completed_at>=:start AND pt.completed_at<:stop) pt_count,
                  COALESCE((SELECT SUM(pt.commission_amount) FROM pt_sessions pt WHERE pt.trainer_id=t.id AND pt.status='COMPLETED'
                    AND pt.completed_at>=:start AND pt.completed_at<:stop),0) commission,
                  (SELECT COUNT(*) FROM classes c WHERE c.trainer_id=t.id AND c.status<>'CANCELLED'
                    AND c.ends_at>=:start AND c.ends_at<:stop AND (c.status='COMPLETED'
                      OR (c.ends_at<=:now AND EXISTS (SELECT 1 FROM class_bookings cb
                          WHERE cb.class_id=c.id AND cb.status IN ('ATTENDED','NO_SHOW'))))) classes_count
                FROM trainers t WHERE (:trainer IS NULL OR t.id=:trainer)
                ORDER BY t.full_name,t.id
                """)).param("trainer", trainerId).param("now", java.sql.Timestamp.from(clock.instant()))
                .query((rs, index) -> new TrainerTotal(rs.getLong("id"), rs.getString("full_name"),
                        rs.getLong("pt_count"), rs.getLong("classes_count"), rs.getBigDecimal("commission"))).list();
        var salaries = db.sql("""
                SELECT trainer_id,effective_from,monthly_base_salary FROM trainer_compensation_settings
                WHERE effective_from<=:end AND (:trainer IS NULL OR trainer_id=:trainer)
                ORDER BY trainer_id,effective_from
                """).param("end", range.to()).param("trainer", trainerId)
                .query((rs, index) -> new Salary(rs.getLong(1), rs.getObject(2, LocalDate.class), rs.getBigDecimal(3)))
                .list().stream().collect(java.util.stream.Collectors.groupingBy(Salary::trainer));
        return trainers.stream().map(trainer -> {
            BigDecimal base = proRatedSalary(range, salaries.getOrDefault(trainer.id(), List.of()));
            return new Compensation(Long.toString(trainer.id()), trainer.name(), trainer.sessions(), trainer.classes(),
                    base.toPlainString(), trainer.commission().toPlainString(), base.add(trainer.commission()).toPlainString());
        }).toList();
    }

    @Transactional(readOnly = true)
    public Dashboard dashboard(Range selected, PhaseActor actor) {
        LocalDate today = today();
        var counts = memberCounts(today);
        int remindDays = db.sql("SELECT JSON_UNQUOTE(setting_value) FROM gym_settings WHERE setting_key='expiryReminderDays'")
                .query(Integer.class).optional().orElse(7);
        long expiring = db.sql("""
                SELECT COUNT(*) FROM (
                    SELECT m.member_id FROM member_memberships m JOIN members h ON h.id=m.member_id
                    WHERE h.status='ACTIVE' AND %s GROUP BY m.member_id
                    HAVING MAX(m.ends_on_exclusive)<=:deadline
                ) ending
                """.formatted(EFFECTIVE)).param("today", today).param("deadline", today.plusDays(remindDays))
                .query(Long.class).single();
        boolean finances = actor.managesClub() || actor.has("PAYMENTS_CONFIRM");
        String daily = finances ? revenue(new Range(today, today), GroupBy.DAY).totalVnd() : null;
        String monthly = finances ? revenue(new Range(today.withDayOfMonth(1), today), GroupBy.MONTH).totalVnd() : null;
        var recent = finances ? revenue(new Range(today.minusDays(6), today), GroupBy.DAY).rows() : List.<RevenuePoint>of();
        var annual = finances ? revenue(new Range(today.minusMonths(11).withDayOfMonth(1), today), GroupBy.MONTH).rows()
                : List.<RevenuePoint>of();
        var mix = finances ? revenue(selected, GroupBy.MONTH).breakdown() : List.<CategoryTotal>of();
        Long low = actor.managesClub() || actor.has("INVENTORY_WRITE") ? countLowStock(today) : null;
        Long pending = actor.managesClub() || actor.has("FOOD_ORDERS_MANAGE")
                ? count("SELECT COUNT(*) FROM food_orders WHERE status='PENDING'") : null;
        return new Dashboard(counts.total(), counts.active(), counts.expired(), expiring,
                count("SELECT COUNT(*) FROM trainers WHERE status='ACTIVE'"),
                count("SELECT COUNT(*) FROM classes WHERE status<>'CANCELLED'"), daily, monthly,
                count("SELECT (SELECT COUNT(*) FROM orders WHERE status<>'CANCELLED')+(SELECT COUNT(*) FROM food_orders WHERE status<>'CANCELLED')"),
                low, pending, recent, annual, mix, newMembers(selected, GroupBy.MONTH),
                finances ? top(selected, ItemType.PRODUCT, 5) : List.of(), finances ? top(selected, ItemType.FOOD, 5) : List.of(),
                db.sql("SELECT COUNT(*) FROM equipment WHERE status<>'RETIRED' AND next_maintenance_on<=:today")
                        .param("today", today).query(Long.class).single());
    }

    private List<MemberPoint> newMembers(Range range, GroupBy group) {
        Map<String, Long> counts = new LinkedHashMap<>();
        for (String key : group.keys(range)) {
            counts.put(key, 0L);
        }
        range.days(db.sql("""
                SELECT DATE_FORMAT(joined_on,:format) bucket, COUNT(*) fresh
                FROM members WHERE joined_on BETWEEN :firstDay AND :lastDay
                GROUP BY bucket
                """)).param("format", group.sqlFormat()).query((rs, index) ->
                        new MemberPoint(rs.getString("bucket"), rs.getLong("fresh"))).list()
                .forEach(point -> counts.put(point.period(), point.newMembers()));
        return counts.entrySet().stream().map(row -> new MemberPoint(row.getKey(), row.getValue())).toList();
    }

    private MemberCount memberCounts(LocalDate today) {
        return db.sql("""
                SELECT COUNT(*) total,
                  SUM(h.status='ACTIVE' AND EXISTS(SELECT 1 FROM member_memberships m WHERE m.member_id=h.id AND %s)) active,
                  SUM(h.status='ACTIVE' AND NOT EXISTS(SELECT 1 FROM member_memberships m WHERE m.member_id=h.id
                        AND m.status='ACTIVE' AND m.starts_on<=:today AND m.ends_on_exclusive>:today)
                    AND EXISTS(SELECT 1 FROM member_memberships m WHERE m.member_id=h.id AND m.status='ACTIVE'
                        AND m.ends_on_exclusive<=:today)) expired
                FROM members h WHERE h.status<>'ARCHIVED'
                """.formatted(EFFECTIVE)).param("today", today).query((rs, index) ->
                        new MemberCount(rs.getLong("total"), rs.getLong("active"), rs.getLong("expired"))).single();
    }

    private long countLowStock(LocalDate today) {
        return db.sql("""
                SELECT COUNT(*) FROM products p WHERE p.status='ACTIVE' AND
                     COALESCE((SELECT SUM(l.quantity_available) FROM inventory_lots l WHERE l.product_id=p.id
                                   AND (l.expires_on IS NULL OR l.expires_on>=:today)),0)<=p.reorder_level
                """).param("today", today).query(Long.class).single();
    }

    private long count(String sql) {
        return db.sql(sql).query(Long.class).single();
    }

    private LocalDate today() {
        return LocalDate.now(clock.withZone(ClubHours.ZONE));
    }

    private static BigDecimal proRatedSalary(Range range, List<Salary> salaries) {
        BigDecimal total = BigDecimal.ZERO;
        for (int index = 0; index < salaries.size(); index++) {
            Salary rate = salaries.get(index);
            LocalDate start = rate.from().isAfter(range.from()) ? rate.from() : range.from();
            LocalDate stop = range.to().plusDays(1);
            if (index + 1 < salaries.size() && salaries.get(index + 1).from().isBefore(stop)) {
                stop = salaries.get(index + 1).from();
            }
            while (start.isBefore(stop)) {
                LocalDate endOfMonth = start.withDayOfMonth(1).plusMonths(1);
                LocalDate end = endOfMonth.isBefore(stop) ? endOfMonth : stop;
                long days = ChronoUnit.DAYS.between(start, end);
                total = total.add(rate.monthly().multiply(BigDecimal.valueOf(days))
                        .divide(BigDecimal.valueOf(start.lengthOfMonth()), MathContext.DECIMAL128));
                start = end;
            }
        }
        return total.setScale(0, RoundingMode.HALF_UP);
    }

    private record RevenueRow(String bucket, Category category, BigDecimal amount) {}
    private record MemberCount(long total, long active, long expired) {}
    private record RenewalCount(long eligible, long renewed) {}
    private record TrainerTotal(long id, String name, long sessions, long classes, BigDecimal commission) {}
    private record Salary(long trainer, LocalDate from, BigDecimal monthly) {}

    private static final class Totals {
        private final Map<Category, BigDecimal> values = new EnumMap<>(Category.class);
        void add(Category category, BigDecimal amount) { values.merge(category, amount, BigDecimal::add); }
        BigDecimal at(Category category) { return values.getOrDefault(category, BigDecimal.ZERO); }
        BigDecimal all() { return values.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add); }
        List<CategoryTotal> categories() {
            return Arrays.stream(Category.values()).map(category -> new CategoryTotal(category, at(category).toPlainString())).toList();
        }
        RevenuePoint point(String key) {
            return new RevenuePoint(key, all().toPlainString(), at(Category.MEMBERSHIP).toPlainString(), at(Category.PT).toPlainString(),
                    at(Category.RETAIL).toPlainString(), at(Category.FOOD).toPlainString());
        }
    }
}
