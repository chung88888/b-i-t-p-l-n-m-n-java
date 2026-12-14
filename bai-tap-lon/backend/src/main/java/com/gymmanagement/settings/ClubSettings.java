package com.gymmanagement.settings;

import com.gymmanagement.membership.ClubHours;
import com.gymmanagement.membership.ClubHours.Window;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ClubSettings {

    private final JdbcClient db;

    public ClubSettings(JdbcClient db) {
        this.db = db;
    }

    @Transactional
    public Club update(Patch input, long actor) {
        db.sql("""
                INSERT INTO gym_settings (setting_key, setting_value, updated_by_user_id)
                VALUES ('timezone', JSON_QUOTE(:zone), :actor)
                ON DUPLICATE KEY UPDATE setting_key = 'timezone'
                """).param("zone", ClubHours.ZONE.getId()).param("actor", actor).update();
        if (input.name() != null) {
            save("name", input.name().strip(), actor, true);
        }
        if (input.expiryReminderDays() != null) {
            save("expiryReminderDays", input.expiryReminderDays().toString(), actor, false);
        }
        if (input.openingHours() != null) {
            List<Window> windows = ClubHours.validate(input.openingHours());
            db.sql("DELETE FROM club_opening_hours").update();
            for (Window window : windows) {
                db.sql("""
                        INSERT INTO club_opening_hours (weekday,opens_minute,closes_minute,updated_by_user_id)
                        VALUES (:day,:opens,:closes,:actor)
                        """).param("day", window.weekday()).param("opens", ClubHours.parseMinute(window.opensAt()))
                        .param("closes", ClubHours.parseMinute(window.closesAt())).param("actor", actor).update();
            }
        }
        db.sql("""
                INSERT INTO audit_logs (actor_user_id,action,object_type,outcome)
                VALUES (:actor,'CLUB_SETTINGS_UPDATED','SETTINGS','SUCCESS')
                """).param("actor", actor).update();
        return current();
    }

    public List<Window> hours() {
        return db.sql("SELECT weekday, opens_minute, closes_minute FROM club_opening_hours ORDER BY weekday,opens_minute")
                .query((rs, index) -> new Window(rs.getInt(1), ClubHours.formatMinute(rs.getInt(2)),
                        ClubHours.formatMinute(rs.getInt(3)))).list();
    }

    Club current() {
        return new Club(setting("name", "FITZONE GYM & YOGA"), ClubHours.ZONE.getId(), hours(),
                Integer.parseInt(setting("expiryReminderDays", "7")));
    }

    private String setting(String key, String fallback) {
        return db.sql("SELECT JSON_UNQUOTE(setting_value) FROM gym_settings WHERE setting_key=:key")
                .param("key", key).query(String.class).optional().orElse(fallback);
    }

    private void save(String key, String value, long actor, boolean text) {
        String expression = text ? "JSON_QUOTE(:value)" : "CAST(:value AS JSON)";
        db.sql("""
                INSERT INTO gym_settings (setting_key,setting_value,updated_by_user_id)
                VALUES (:key,%s,:actor)
                ON DUPLICATE KEY UPDATE setting_value=%s, updated_by_user_id=:actor
                """.formatted(expression, expression))
                .param("key", key).param("value", value).param("actor", actor).update();
    }

    record Club(String name, String timezone, List<Window> openingHours, int expiryReminderDays) {}

    record Patch(@Size(max = 160) @Pattern(regexp = ".*\\S.*") String name,
                 @Pattern(regexp = "Asia/Ho_Chi_Minh") String timezone,
                 List<Window> openingHours, @Min(0) @Max(365) Integer expiryReminderDays) {}
}
