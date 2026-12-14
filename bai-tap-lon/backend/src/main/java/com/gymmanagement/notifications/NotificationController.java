package com.gymmanagement.notifications;

import com.gymmanagement.common.ApiException;
import com.gymmanagement.common.ApiResponse;
import com.gymmanagement.common.PageResponse;
import com.gymmanagement.common.PhaseActor;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/notifications")
class NotificationController {

    private final Inbox inbox;

    NotificationController(Inbox inbox) {
        this.inbox = inbox;
    }

    @GetMapping
    PageResponse<Item> list(@RequestParam(required = false) String type, @RequestParam(required = false) Boolean isRead,
                            @RequestParam(defaultValue = "1") int page, @RequestParam(defaultValue = "20") int pageSize,
                            Authentication caller) {
        return inbox.list(PhaseActor.from(caller).userId(), type, isRead, page, pageSize);
    }

    @PatchMapping("/{id}")
    ApiResponse<Item> mark(@PathVariable long id, @Valid @RequestBody Mark input, Authentication caller) {
        return ApiResponse.ok(inbox.mark(PhaseActor.from(caller).userId(), id, input.isRead()));
    }

    record Mark(@NotNull Boolean isRead) {}
    record Resource(String type, String id) {}
    record Item(String id, String type, String title, String message, Resource relatedResource, Instant createdAt,
                Instant readAt) {}

    @Service
    static class Inbox {
        private final JdbcClient db;

        Inbox(JdbcClient db) {
            this.db = db;
        }

        PageResponse<Item> list(long actor, String type, Boolean read, int page, int size) {
            int offset = PageResponse.offset(page, size);
            String where = """
                    WHERE recipient_user_id=:actor AND (:type IS NULL OR type=:type)
                      AND (:read IS NULL OR (read_at IS NOT NULL)=:read)
                    """;
            long total = filters(db.sql("SELECT COUNT(*) FROM notifications " + where), actor, type, read)
                    .query(Long.class).single();
            var entries = filters(db.sql("SELECT * FROM notifications " + where
                            + " ORDER BY created_at DESC,id DESC LIMIT :size OFFSET :offset"), actor, type, read)
                    .param("size", size).param("offset", offset).query(this::map).list();
            return PageResponse.of(entries, page, size, total);
        }

        @Transactional
        public Item mark(long actor, long id, boolean read) {
            db.sql("""
                    UPDATE notifications SET read_at=CASE WHEN :read THEN COALESCE(read_at,UTC_TIMESTAMP(6)) ELSE NULL END
                    WHERE id=:id AND recipient_user_id=:actor
                    """).param("read", read).param("id", id).param("actor", actor).update();
            return db.sql("SELECT * FROM notifications WHERE id=:id AND recipient_user_id=:actor").param("id", id)
                    .param("actor", actor).query(this::map).optional().orElseThrow(() ->
                            new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "Không tìm thấy thông báo."));
        }

        private JdbcClient.StatementSpec filters(JdbcClient.StatementSpec sql, long actor, String type, Boolean read) {
            return sql.param("actor", actor).param("type", type).param("read", read);
        }

        private Item map(ResultSet row, int index) throws SQLException {
            Timestamp readAt = row.getTimestamp("read_at");
            String relatedId = row.getString("related_object_id");
            Resource resource = relatedId == null ? null : new Resource(row.getString("related_object_type"), relatedId);
            return new Item(row.getString("id"), row.getString("type"), row.getString("title"), row.getString("message"),
                    resource, row.getTimestamp("created_at").toInstant(), readAt == null ? null : readAt.toInstant());
        }
    }
}
