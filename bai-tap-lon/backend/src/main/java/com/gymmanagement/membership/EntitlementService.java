package com.gymmanagement.membership;

import com.gymmanagement.common.ApiException;
import com.gymmanagement.membership.MembershipDtos.ServiceCode;
import com.gymmanagement.settings.ClubSettings;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

@Service
public class EntitlementService {

    private final JdbcClient db;
    private final PlanStore plans;
    private final ClubSettings club;

    EntitlementService(JdbcClient db, PlanStore plans, ClubSettings club) {
        this.db = db;
        this.plans = plans;
        this.club = club;
    }

    /**
     * Called inside the caller's transaction after it has locked the member row.
     * Membership edits also lock that row before affecting usage.
     */
    public long require(long memberId, String serviceCode, Instant startsAt, Instant endsAt) {
        if (!startsAt.isBefore(endsAt)) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "VALIDATION_ERROR", "Khoảng thời gian không hợp lệ.");
        }
        String memberStatus = db.sql("SELECT status FROM members WHERE id=:id").param("id", memberId)
                .query(String.class).optional().orElseThrow(() -> new ApiException(
                        HttpStatus.NOT_FOUND, "NOT_FOUND", "Không tìm thấy hội viên."));
        if (!"ACTIVE".equals(memberStatus)) {
            throw conflict("MEMBER_INACTIVE", "Hội viên đang ngừng hoạt động.");
        }

        LocalDate firstDay = startsAt.atZone(ClubHours.ZONE).toLocalDate();
        LocalDate lastDay = endsAt.minusNanos(1).atZone(ClubHours.ZONE).toLocalDate();
        var candidates = db.sql("""
                SELECT m.id, m.starts_on, m.ends_on_exclusive, m.plan_snapshot, m.session_limit,
                  EXISTS(SELECT 1 FROM membership_freezes f WHERE f.membership_id=m.id
                    AND f.starts_on<=:last AND COALESCE(f.resumed_on,f.ends_on_exclusive)>:first) AS frozen,
                  (SELECT COUNT(*) FROM pt_sessions pt WHERE pt.membership_id=m.id
                    AND pt.status IN ('CONFIRMED','COMPLETED')) AS sessions_used
                FROM member_memberships m
                WHERE m.member_id=:member AND m.status='ACTIVE'
                ORDER BY m.ends_on_exclusive,m.id
                """).param("member", memberId).param("first", firstDay).param("last", lastDay)
                .query((rs, index) -> new Candidate(rs.getLong("id"), rs.getObject("starts_on", LocalDate.class),
                        rs.getObject("ends_on_exclusive", LocalDate.class), rs.getString("plan_snapshot"),
                        rs.getObject("session_limit", Integer.class), rs.getBoolean("frozen"),
                        rs.getInt("sessions_used"))).list();

        ServiceCode service = ServiceCode.valueOf(serviceCode);
        var clubHours = club.hours();
        List<String> failures = new java.util.ArrayList<>();
        for (Candidate candidate : candidates) {
            var snapshot = plans.snapshot(candidate.snapshot());
            if (!snapshot.serviceCodes().contains(service) || candidate.start().isAfter(firstDay)) {
                continue;
            }
            if (!candidate.end().isAfter(lastDay)) {
                failures.add("MEMBERSHIP_EXPIRED");
                continue;
            }
            if (candidate.frozen()) {
                failures.add("MEMBERSHIP_FROZEN");
                continue;
            }
            if (!ClubHours.covers(clubHours, startsAt, endsAt)
                    || (!snapshot.accessWindows().isEmpty()
                    && !ClubHours.covers(ClubHours.validate(snapshot.accessWindows()), startsAt, endsAt))) {
                failures.add("OUTSIDE_ACCESS_WINDOW");
                continue;
            }
            if (service == ServiceCode.PT && (candidate.limit() == null || candidate.limit() <= candidate.used())) {
                failures.add("PT_SESSIONS_EXHAUSTED");
                continue;
            }
            return candidate.id();
        }
        if (failures.contains("PT_SESSIONS_EXHAUSTED")) {
            throw conflict("PT_SESSIONS_EXHAUSTED", "Gói PT đã hết số buổi có thể đặt.");
        }
        if (failures.contains("OUTSIDE_ACCESS_WINDOW")) {
            throw conflict("OUTSIDE_ACCESS_WINDOW", "Ngoài khung giờ sử dụng của phòng tập hoặc gói tập.");
        }
        if (failures.contains("MEMBERSHIP_FROZEN")) {
            throw conflict("MEMBERSHIP_FROZEN", "Gói tập đang trong thời gian bảo lưu.");
        }
        if (failures.contains("MEMBERSHIP_EXPIRED")) {
            throw conflict("MEMBERSHIP_EXPIRED", "Gói tập đã hết hạn cho thời gian yêu cầu.");
        }
        throw conflict("ENTITLEMENT_REQUIRED", "Hội viên chưa có gói phù hợp và đã thanh toán.");
    }

    static ApiException conflict(String code, String message) {
        return new ApiException(HttpStatus.CONFLICT, code, message);
    }

    private record Candidate(long id, LocalDate start, LocalDate end, String snapshot, Integer limit,
                             boolean frozen, int used) {}
}
