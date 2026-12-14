package com.gymmanagement.members;

import com.gymmanagement.common.ApiException;
import com.gymmanagement.common.PageResponse;
import com.gymmanagement.common.PhaseActor;
import com.gymmanagement.common.SqlWrite;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class HealthRecordService {

    private final JdbcClient database;
    private final MemberDirectory members;
    private final HealthRecordEncryption encryption;
    private final Clock clock;

    HealthRecordService(JdbcClient database, MemberDirectory members, HealthRecordEncryption encryption, Clock clock) {
        this.database = database;
        this.members = members;
        this.encryption = encryption;
        this.clock = clock;
    }

    @Transactional
    public PageResponse<HealthRecordDtos.Summary> list(long memberId, PhaseActor actor, int page, int pageSize) {
        int offset = PageResponse.offset(page, pageSize);
        MemberDirectory.Identity member = members.find(memberId);
        boolean measurementsOnly = false;
        if (!canWrite(actor) && !(actor.has("ROLE_MEMBER") && member.ownedBy(actor.userId()))) {
            if (actor.has("ROLE_TRAINER") && members.isAssignedTrainer(memberId, actor.userId())) {
                measurementsOnly = true;
            } else if (actor.has("ROLE_STAFF") && !actor.has("ROLE_MEMBER") && !actor.has("ROLE_TRAINER")) {
                throw forbidden();
            } else {
                throw MemberDirectory.notFound();
            }
        }

        long total = database.sql("SELECT COUNT(*) FROM health_records WHERE member_id = :memberId")
            .param("memberId", memberId).query(Long.class).single();
        boolean omitSensitive = measurementsOnly;
        List<HealthRecordDtos.Summary> data = database.sql("""
            SELECT id, record_key, measured_at, encrypted_payload, nonce, key_id
            FROM health_records WHERE member_id = :memberId
            ORDER BY measured_at DESC, id DESC LIMIT :limit OFFSET :offset
            """).param("memberId", memberId).param("limit", pageSize).param("offset", offset)
            .query((row, index) -> {
                var stored = new HealthRecordEncryption.Encrypted(row.getBytes("encrypted_payload"),
                    row.getBytes("nonce"), row.getString("key_id"));
                var payload = encryption.decrypt(memberId, row.getString("record_key"), stored);
                Instant measuredAt = row.getObject("measured_at", LocalDateTime.class).toInstant(ZoneOffset.UTC);
                return HealthRecordDtos.Summary.from(row.getLong("id"), memberId, measuredAt, payload, omitSensitive);
            }).list();
        audit(actor, memberId, "HEALTH_RECORDS_VIEWED");
        return PageResponse.of(data, page, pageSize, total);
    }

    @Transactional
    public HealthRecordDtos.Summary create(long memberId, PhaseActor actor, HealthRecordDtos.Write input) {
        if (!canWrite(actor)) {
            throw forbidden();
        }
        if (members.lock(memberId).status().equals("ARCHIVED")) {
            throw new ApiException(HttpStatus.CONFLICT, "MEMBER_INACTIVE", "Hồ sơ hội viên đã lưu trữ.");
        }
        Instant measuredAt = input.measuredAt().truncatedTo(ChronoUnit.MICROS);
        var payload = input.payload();
        if (measuredAt.isAfter(clock.instant()) || payload.isEmpty()
                || measuredAt.isBefore(Instant.parse("1900-01-01T00:00:00Z"))) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "VALIDATION_ERROR",
                "Nhập thời điểm và ít nhất một chỉ số hoặc thông tin sức khỏe.");
        }
        String recordKey = UUID.randomUUID().toString();
        var data = encryption.encrypt(memberId, recordKey, payload);
        long id = SqlWrite.insert(database.sql("""
            INSERT INTO health_records (member_id, recorded_by_user_id, measured_at,
                record_key, encrypted_payload, nonce, key_id)
            VALUES (:memberId, :actor, :measuredAt, :recordKey, :ciphertext, :nonce, :keyId)
            """).param("memberId", memberId).param("actor", actor.userId())
            .param("measuredAt", LocalDateTime.ofInstant(measuredAt, ZoneOffset.UTC))
            .param("recordKey", recordKey).param("ciphertext", data.ciphertext())
            .param("nonce", data.nonce()).param("keyId", data.keyId()));
        audit(actor, memberId, "HEALTH_RECORD_CREATED");
        return HealthRecordDtos.Summary.from(id, memberId, measuredAt, payload, false);
    }

    private static boolean canWrite(PhaseActor actor) {
        return actor.managesClub() || (actor.has("ROLE_STAFF") && actor.has("HEALTH_RECORDS_WRITE"));
    }

    private void audit(PhaseActor actor, long memberId, String action) {
        database.sql("""
            INSERT INTO audit_logs (actor_user_id, action, object_type, object_id, outcome)
            VALUES (:actor, :action, 'HEALTH_RECORD', :member, 'SUCCESS')
            """).param("actor", actor.userId()).param("action", action).param("member", memberId).update();
    }

    private static ApiException forbidden() {
        return new ApiException(HttpStatus.FORBIDDEN, "FORBIDDEN", "Bạn không có quyền truy cập hồ sơ sức khỏe.");
    }
}
