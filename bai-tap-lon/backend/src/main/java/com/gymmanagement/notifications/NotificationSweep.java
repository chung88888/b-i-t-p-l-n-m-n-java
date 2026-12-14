package com.gymmanagement.notifications;

import com.gymmanagement.membership.ClubHours;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@EnableScheduling
class NotificationSweep {

    private static final String INSERT = """
            INSERT INTO notifications(recipient_user_id,type,title,message,related_object_type,related_object_id,dedupe_key)
            """;
    private static final String DEDUPE = " ON DUPLICATE KEY UPDATE dedupe_key=notifications.dedupe_key";
    private static final String MANAGEMENT = """
            EXISTS (SELECT 1 FROM user_roles ur JOIN roles r ON r.id=ur.role_id
              WHERE ur.user_id=u.id AND r.code IN ('ADMIN','MANAGER'))
            """;

    private final JdbcClient db;
    private final Clock clock;
    private final boolean enabled;

    NotificationSweep(JdbcClient db, Clock clock, @Value("${spring.datasource.url:}") String datasource,
                      @Value("${app.notifications.enabled:true}") boolean enabled) {
        this.db = db;
        this.clock = clock;
        this.enabled = enabled && datasource.startsWith("jdbc:mysql:");
    }

    @Scheduled(initialDelayString = "${app.notifications.initial-delay-ms:45000}",
            fixedDelayString = "${app.notifications.interval-ms:3600000}")
    void refresh() {
        if (!enabled) {
            return;
        }
        var now = clock.instant();
        LocalDate today = LocalDate.ofInstant(now, ClubHours.ZONE);
        int reminder = db.sql("SELECT JSON_UNQUOTE(setting_value) FROM gym_settings WHERE setting_key='expiryReminderDays'")
                .query(Integer.class).optional().orElse(7);
        db.sql(INSERT + """
                SELECT h.user_id, CASE WHEN m.ends_on_exclusive<=:today THEN 'MEMBERSHIP_EXPIRED' ELSE 'MEMBERSHIP_EXPIRING' END,
                    CASE WHEN m.ends_on_exclusive<=:today THEN 'Gói tập đã hết hạn' ELSE 'Gói tập sắp hết hạn' END,
                    CONCAT('Ngày hết hiệu lực: ', DATE_FORMAT(m.ends_on_exclusive,'%d/%m/%Y'), '.'),
                    'MEMBERSHIP',m.id,CONCAT(
                        CASE WHEN m.ends_on_exclusive<=:today THEN 'expired:' ELSE 'expiring:' END,
                        m.id,':',m.ends_on_exclusive)
                FROM member_memberships m JOIN members h ON h.id=m.member_id
                WHERE h.user_id IS NOT NULL AND h.status='ACTIVE' AND m.status='ACTIVE'
                  AND m.ends_on_exclusive BETWEEN :recent AND :near
                """ + DEDUPE).param("today", today).param("recent", today.minusDays(1))
                .param("near", today.plusDays(reminder)).update();
        db.sql(INSERT + """
                SELECT h.user_id,'MEMBER_BIRTHDAY','Chúc mừng sinh nhật',
                       'FITZONE chúc bạn một ngày sinh nhật vui vẻ.','MEMBER',h.id,
                       CONCAT('birthday:',h.id,':',YEAR(:today))
                FROM members h WHERE h.user_id IS NOT NULL AND h.status='ACTIVE'
                    AND MONTH(h.birth_date)=MONTH(:today) AND DAY(h.birth_date)=DAY(:today)
                """ + DEDUPE).param("today", today).update();
        db.sql(INSERT + """
                SELECT h.user_id,'CLASS_UPCOMING','Lớp tập sắp bắt đầu',CONCAT('Lớp: ',c.name,'.'),
                       'CLASS',c.id,CONCAT('class-upcoming:',b.id,':',c.starts_at)
                FROM class_bookings b JOIN classes c ON c.id=b.class_id JOIN members h ON h.id=b.member_id
                WHERE h.user_id IS NOT NULL AND h.status='ACTIVE' AND b.status='CONFIRMED' AND c.status='SCHEDULED'
                    AND c.starts_at>:now AND c.starts_at<=:soon
                """ + DEDUPE).param("now", Timestamp.from(now)).param("soon", Timestamp.from(now.plus(2, ChronoUnit.HOURS))).update();
        db.sql(INSERT + """
                SELECT h.user_id,'PT_UPCOMING','Buổi PT sắp bắt đầu',CONCAT('Huấn luyện viên: ',t.full_name,'.'),
                       'PT_SESSION',s.id,CONCAT('pt-upcoming:',s.id)
                FROM pt_sessions s JOIN trainers t ON t.id=s.trainer_id JOIN members h ON h.id=s.member_id
                WHERE h.user_id IS NOT NULL AND h.status='ACTIVE' AND s.status='CONFIRMED'
                    AND s.starts_at>:now AND s.starts_at<=:soon
                """ + DEDUPE).param("now", Timestamp.from(now)).param("soon", Timestamp.from(now.plus(2, ChronoUnit.HOURS))).update();
        db.sql(INSERT + """
                SELECT u.id,'MAINTENANCE_DUE','Thiết bị đến hạn bảo trì',CONCAT(e.name,' cần kiểm tra bảo trì.'),
                       'EQUIPMENT',e.id,CONCAT('maintenance:',e.id,':',e.next_maintenance_on)
                FROM equipment e CROSS JOIN users u
                WHERE e.status IN ('AVAILABLE','BROKEN') AND e.next_maintenance_on<=:today AND u.status='ACTIVE'
                  AND %s
                """.formatted(MANAGEMENT) + DEDUPE).param("today", today).update();
        db.sql(INSERT + """
                SELECT u.id,'LOW_STOCK','Sản phẩm sắp hết hàng',CONCAT(p.name,' đã chạm ngưỡng tồn kho.'),
                       'PRODUCT',p.id,CONCAT('low-stock:',p.id,':',:today)
                FROM products p CROSS JOIN users u
                WHERE p.status='ACTIVE' AND u.status='ACTIVE' AND (%s OR EXISTS (
                    SELECT 1 FROM staff_task_grants g JOIN user_roles ur ON ur.user_id=g.user_id
                    JOIN roles r ON r.id=ur.role_id AND r.code='STAFF'
                    WHERE g.user_id=u.id AND g.capability='INVENTORY_WRITE'))
                  AND COALESCE((SELECT SUM(l.quantity_available) FROM inventory_lots l WHERE l.product_id=p.id
                      AND (l.expires_on IS NULL OR l.expires_on>=:today)),0)<=p.reorder_level
                """.formatted(MANAGEMENT) + DEDUPE).param("today", today).update();
    }
}
