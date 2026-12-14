package com.gymmanagement.identity;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class IdentityAudit {

    private final JdbcClient database;

    IdentityAudit(JdbcClient database) {
        this.database = database;
    }

    void record(Long actorId, String action, String objectType, Long objectId) {
        database.sql("""
            INSERT INTO audit_logs (actor_user_id, action, object_type, object_id, outcome)
            VALUES (:actorId, :action, :objectType, :objectId, 'SUCCESS')
            """).param("actorId", actorId).param("action", action).param("objectType", objectType)
            .param("objectId", objectId).update();
    }
}
