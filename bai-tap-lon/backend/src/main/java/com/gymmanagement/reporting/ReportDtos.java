package com.gymmanagement.reporting;

import com.gymmanagement.common.ApiException;
import com.gymmanagement.membership.ClubHours;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;

final class ReportDtos {

    private ReportDtos() {}

    enum GroupBy {
        DAY("%Y-%m-%d"), MONTH("%Y-%m"), YEAR("%Y");

        private final String sqlFormat;

        GroupBy(String sqlFormat) { this.sqlFormat = sqlFormat; }
        String sqlFormat() { return sqlFormat; }

        private LocalDate next(LocalDate date) {
            return switch (this) {
                case DAY -> date.plusDays(1);
                case MONTH -> date.withDayOfMonth(1).plusMonths(1);
                case YEAR -> date.withDayOfYear(1).plusYears(1);
            };
        }

        private String key(LocalDate date) {
            return switch (this) {
                case DAY -> date.toString();
                case MONTH -> date.format(DateTimeFormatter.ofPattern("uuuu-MM"));
                case YEAR -> Integer.toString(date.getYear());
            };
        }

        List<String> keys(Range range) {
            List<String> keys = new ArrayList<>();
            for (LocalDate date = range.from(); !date.isAfter(range.to()); date = next(date)) {
                keys.add(key(date));
            }
            return keys;
        }
    }

    enum Category { MEMBERSHIP, PT, RETAIL, FOOD }

    enum ItemType { PRODUCT, FOOD }

    record Range(LocalDate from, LocalDate to) {
        static Range resolve(LocalDate from, LocalDate to, Clock clock) {
            LocalDate finish = to == null ? LocalDate.now(clock.withZone(ClubHours.ZONE)) : to;
            LocalDate start = from == null ? finish.withDayOfMonth(1) : from;
            if (start.isAfter(finish) || start.getYear() < 1900 || finish.getYear() > 9998
                    || ChronoUnit.DAYS.between(start, finish) > 1826) {
                throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "VALIDATION_ERROR",
                        "Khoảng ngày báo cáo phải hợp lệ và tối đa 5 năm.");
            }
            return new Range(start, finish);
        }

        JdbcClient.StatementSpec times(JdbcClient.StatementSpec sql) {
            return sql.param("start", Timestamp.from(from.atStartOfDay(ClubHours.ZONE).toInstant()))
                    .param("stop", Timestamp.from(to.plusDays(1).atStartOfDay(ClubHours.ZONE).toInstant()));
        }

        JdbcClient.StatementSpec days(JdbcClient.StatementSpec sql) {
            return sql.param("firstDay", from).param("lastDay", to);
        }
    }

    record RevenuePoint(String period, String totalVnd, String membershipVnd, String ptVnd, String retailVnd,
                        String foodVnd) {}
    record CategoryTotal(Category type, String totalVnd) {}
    record Revenue(LocalDate from, LocalDate to, GroupBy groupBy, String totalVnd, List<CategoryTotal> breakdown,
                   List<RevenuePoint> rows) {}
    record MemberPoint(String period, long newMembers) {}
    record Members(List<MemberPoint> rows, long renewedCount, long eligibleCount, double renewalRate,
                   long activeMembers, long expiredMembers) {}
    record TopItem(String id, String name, long quantity, String totalVnd) {}
    record Compensation(String trainerId, String trainerName, long completedSessions, long completedClasses,
                        String baseSalaryVnd, String commissionVnd, String totalVnd) {}
    record Dashboard(long totalMembers, long activeMembers, long expiredMembers, long expiringMembers,
                     long totalTrainers, long totalClasses, String revenueTodayVnd, String revenueMonthVnd,
                     long totalOrders, Long lowStockProducts, Long pendingFoodOrders, List<RevenuePoint> revenue7Days,
                     List<RevenuePoint> revenue12Months, List<CategoryTotal> revenueBreakdown, List<MemberPoint> newMembers,
                     List<TopItem> topProducts, List<TopItem> topFood, long maintenanceDue) {}
}
