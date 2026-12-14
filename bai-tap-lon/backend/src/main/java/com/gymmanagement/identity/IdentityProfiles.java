package com.gymmanagement.identity;

import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class IdentityProfiles {

    private final JdbcClient database;

    IdentityProfiles(JdbcClient database) {
        this.database = database;
    }

    void createMember(UserAccount account, String phone, LocalDate joinedOn) {
        String code = "FIT-" + UUID.randomUUID().toString().replace("-", "").toUpperCase(Locale.ROOT);
        database.sql("""
            INSERT INTO members (user_id, code, full_name, phone, email, joined_on, status)
            VALUES (:userId, :code, :name, :phone, :email, :joinedOn, 'ACTIVE')
            """)
            .param("userId", account.id()).param("code", code).param("name", account.fullName())
            .param("phone", phone).param("email", account.email()).param("joinedOn", joinedOn)
            .update();
    }

    String memberId(long userId) {
        return database.sql("SELECT id FROM members WHERE user_id = :userId AND status = 'ACTIVE'")
            .param("userId", userId).query(Long.class).optional().map(String::valueOf).orElse(null);
    }

    String trainerId(long userId) {
        return database.sql("SELECT id FROM trainers WHERE user_id = :userId AND status = 'ACTIVE'")
            .param("userId", userId).query(Long.class).optional().map(String::valueOf).orElse(null);
    }

    List<String> staffPermissions(long userId) {
        return database.sql("""
            SELECT capability FROM staff_task_grants WHERE user_id = :userId ORDER BY capability
            """)
            .param("userId", userId).query(String.class).list();
    }
}
