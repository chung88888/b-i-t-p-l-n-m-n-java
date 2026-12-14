package com.gymmanagement.members;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.gymmanagement.common.ApiException;
import com.gymmanagement.common.PageResponse;
import com.gymmanagement.common.PhaseActor;
import com.gymmanagement.common.SqlWrite;
import jakarta.validation.Validator;
import java.net.URI;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class MemberService {

    private static final String COLUMNS = """
        SELECT m.id, m.code, m.full_name, m.birth_date, m.gender, m.phone, m.email, m.address,
               m.joined_on, m.status, m.avatar_url, m.note, m.created_at, m.user_id
        FROM members m
        """;
    private static final String FILTERS = """
        WHERE (:term IS NULL OR LOWER(m.code) LIKE :term ESCAPE '!'
            OR LOWER(m.full_name) LIKE :term ESCAPE '!' OR m.phone LIKE :term ESCAPE '!')
          AND ((:status IS NULL AND m.status <> 'ARCHIVED') OR m.status = :status)
          AND (:planId IS NULL OR EXISTS (
              SELECT 1 FROM member_memberships g WHERE g.member_id = m.id AND g.plan_id = :planId
                  AND g.status = 'ACTIVE' AND g.starts_on <= :today AND g.ends_on_exclusive > :today
          ))
        """;
    private static final Map<String, String> SORT_COLUMNS = Map.of(
        "code", "m.code", "fullName", "m.full_name", "registeredOn", "m.joined_on", "createdAt", "m.created_at");
    private static final LocalDate EARLIEST_BIRTH_DATE = LocalDate.of(1900, 1, 1);
    private static final Set<String> SELF_FIELDS = Set.of("fullName", "birthDate", "gender", "phone", "address", "avatarUrl");
    private static final Set<String> STAFF_FIELDS = Set.of("email", "notes", "status");
    private static final Set<String> ACTIVE_STATES = Set.of("ACTIVE", "DISABLED");
    private static final Set<String> FILTER_STATES = Set.of("ACTIVE", "DISABLED", "ARCHIVED");

    private final JdbcClient database;
    private final MemberDirectory directory;
    private final ObjectMapper json;
    private final Validator validator;
    private final Clock clock;

    MemberService(JdbcClient database, MemberDirectory directory, ObjectMapper json, Validator validator, Clock clock) {
        this.database = database;
        this.directory = directory;
        this.json = json;
        this.validator = validator;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public PageResponse<MemberDtos.Summary> list(PhaseActor actor, String query, String status, Long planId,
                                                 int page, int pageSize, String sortBy, String sortOrder) {
        actor.requireOperator();
        long offset = PageResponse.offset(page, pageSize);
        String sort = SORT_COLUMNS.get(sortBy);
        boolean ascending = sortOrder.equalsIgnoreCase("asc");
        if (sort == null || (!ascending && !sortOrder.equalsIgnoreCase("desc"))
                || (status != null && !FILTER_STATES.contains(status))
                || (query != null && query.length() > 180) || (planId != null && planId <= 0)) {
            throw invalid("Bộ lọc hoặc sắp xếp hội viên không hợp lệ.");
        }
        String term = query == null || query.isBlank() ? null : "%" + escapeLike(query.strip()) + "%";
        LocalDate today = today();
        long total = applyFilters(database.sql("SELECT COUNT(*) FROM members m " + FILTERS), term, status, planId, today)
            .query(Long.class).single();
        String order = ascending ? " ASC" : " DESC";
        List<MemberDtos.Summary> result = applyFilters(database.sql(COLUMNS + FILTERS + " ORDER BY " + sort
                + order + ", m.id" + order + " LIMIT :limit OFFSET :offset"), term, status, planId, today)
            .param("limit", pageSize).param("offset", offset)
            .query((row, index) -> summary(row)).list();
        return PageResponse.of(result, page, pageSize, total);
    }

    @Transactional(readOnly = true)
    public MemberDtos.Summary get(long memberId, PhaseActor actor) {
        MemberDirectory.Identity member = directory.find(memberId);
        requireOwnOrOperator(actor, member);
        MemberDtos.Summary result = details(memberId);
        return actor.isOperator() ? result : result.omitNotes();
    }

    @Transactional
    public MemberDtos.Summary create(MemberDtos.Write input, PhaseActor actor) {
        actor.requireOperator();
        LocalDate registered = today();
        validate(input, registered);
        String code = "FIT-" + UUID.randomUUID().toString().replace("-", "").toUpperCase(Locale.ROOT);
        long id = SqlWrite.insert(memberParams(database.sql("""
            INSERT INTO members (code, full_name, birth_date, gender, phone, email, address,
                joined_on, status, avatar_url, note)
            VALUES (:code, :fullName, :birthDate, :gender, :phone, :email, :address,
                :registered, 'ACTIVE', :avatarUrl, :notes)
            """), input).param("code", code).param("registered", registered));
        audit(actor.userId(), id, "MEMBER_CREATED");
        return details(id);
    }

    @Transactional
    public MemberDtos.Summary update(long memberId, ObjectNode patch, PhaseActor actor) {
        MemberDirectory.Identity member = directory.lock(memberId);
        requireOwnOrOperator(actor, member);
        if (member.status().equals("ARCHIVED")) {
            throw new ApiException(HttpStatus.CONFLICT, "MEMBER_INACTIVE", "Hồ sơ hội viên đã lưu trữ.");
        }
        MemberDtos.Summary current = details(memberId);
        ObjectNode fields = json.valueToTree(current.toWrite());
        String targetStatus = member.status();
        var incoming = patch.fields();
        while (incoming.hasNext()) {
            var entry = incoming.next();
            String key = entry.getKey();
            JsonNode value = entry.getValue();
            if (!SELF_FIELDS.contains(key)) {
                if (!STAFF_FIELDS.contains(key)) {
                    throw invalid("Có trường hội viên không hợp lệ.");
                }
                if (!actor.isOperator()) {
                    throw forbidden();
                }
            }
            if (key.equals("status")) {
                if (!value.isTextual() || !ACTIVE_STATES.contains(value.asText())) {
                    throw invalid("Trạng thái hội viên không hợp lệ.");
                }
                targetStatus = value.asText();
            } else {
                if (!value.isTextual() && !value.isNull()) {
                    throw invalid("Kiểu dữ liệu hồ sơ không hợp lệ.");
                }
                fields.set(key, value);
            }
        }
        MemberDtos.Write normalized;
        try {
            normalized = json.treeToValue(fields, MemberDtos.Write.class);
        } catch (JsonProcessingException failure) {
            throw invalid("Dữ liệu hồ sơ không hợp lệ.");
        }
        validate(normalized, current.registeredOn());
        if (targetStatus.equals("DISABLED") && !targetStatus.equals(member.status())) {
            requireNoPartiallyPaidMembership(memberId);
        }
        memberParams(database.sql("""
            UPDATE members SET full_name = :fullName, birth_date = :birthDate, gender = :gender,
                phone = :phone, email = :email, address = :address, avatar_url = :avatarUrl,
                status = :status, note = :notes WHERE id = :id
            """), normalized).param("id", memberId).param("status", targetStatus).update();
        audit(actor.userId(), memberId, "MEMBER_UPDATED");
        MemberDtos.Summary result = details(memberId);
        return actor.isOperator() ? result : result.omitNotes();
    }

    @Transactional
    public void archive(long memberId, PhaseActor actor) {
        if (!actor.managesClub()) {
            throw forbidden();
        }
        if (directory.lock(memberId).status().equals("ARCHIVED")) {
            return;
        }
        requireNoPartiallyPaidMembership(memberId);
        database.sql("UPDATE members SET status = 'ARCHIVED' WHERE id = :id").param("id", memberId).update();
        audit(actor.userId(), memberId, "MEMBER_ARCHIVED");
    }

    private MemberDtos.Summary details(long memberId) {
        return database.sql(COLUMNS + " WHERE m.id = :id").param("id", memberId)
            .query((row, index) -> summary(row)).optional().orElseThrow(MemberDirectory::notFound);
    }

    private void requireNoPartiallyPaidMembership(long memberId) {
        boolean hasPartiallyPaid = database.sql("""
            SELECT COUNT(*) FROM member_memberships m
            JOIN membership_transactions t ON t.membership_id = m.id
            JOIN invoices i ON i.membership_transaction_id = t.id
            WHERE m.member_id = :id AND m.status = 'PENDING_PAYMENT' AND i.status = 'PARTIALLY_PAID'
            """).param("id", memberId).query(Long.class).single() > 0;
        if (hasPartiallyPaid) {
            throw new ApiException(HttpStatus.CONFLICT, "MEMBER_HAS_UNSETTLED_PAYMENT",
                "Hội viên còn hóa đơn gói đã thu một phần. Hãy tất toán trước khi đổi trạng thái.");
        }
    }

    private static MemberDtos.Summary summary(ResultSet row) throws SQLException {
        return new MemberDtos.Summary(row.getString("id"), row.getString("code"), row.getString("full_name"),
            row.getObject("birth_date", LocalDate.class), row.getString("gender"), row.getString("phone"),
            row.getString("email"), row.getString("address"), row.getObject("joined_on", LocalDate.class),
            row.getString("status"), row.getString("avatar_url"), row.getString("note"),
            row.getObject("created_at", LocalDateTime.class).toInstant(ZoneOffset.UTC), row.getObject("user_id") != null);
    }

    private static JdbcClient.StatementSpec applyFilters(JdbcClient.StatementSpec spec, String term,
                                                          String status, Long planId, LocalDate today) {
        return spec.param("term", term).param("status", status).param("planId", planId).param("today", today);
    }

    private static JdbcClient.StatementSpec memberParams(JdbcClient.StatementSpec spec, MemberDtos.Write input) {
        String email = trim(input.email());
        return spec.param("fullName", input.fullName().strip()).param("birthDate", input.birthDate())
            .param("gender", input.gender() == null ? null : input.gender().name())
            .param("phone", input.phone()).param("email", email == null ? null : email.toLowerCase(Locale.ROOT))
            .param("address", trim(input.address())).param("avatarUrl", trim(input.avatarUrl()))
            .param("notes", trim(input.notes()));
    }

    private void validate(MemberDtos.Write input, LocalDate registeredOn) {
        var violations = validator.validate(input);
        if (!violations.isEmpty()) {
            throw invalid(violations.iterator().next().getMessage());
        }
        if (input.birthDate() != null && (input.birthDate().isBefore(EARLIEST_BIRTH_DATE)
                || !input.birthDate().isBefore(registeredOn))) {
            throw invalid("Ngày sinh phải từ năm 1900 và trước ngày đăng ký.");
        }
        if (trim(input.avatarUrl()) != null && !validAvatar(input.avatarUrl().strip())) {
            throw invalid("Đường dẫn ảnh phải dùng HTTP hoặc HTTPS.");
        }
    }

    private static boolean validAvatar(String url) {
        try {
            URI uri = URI.create(url);
            return ("https".equalsIgnoreCase(uri.getScheme()) || "http".equalsIgnoreCase(uri.getScheme()))
                && uri.getHost() != null && uri.getUserInfo() == null;
        } catch (IllegalArgumentException malformed) {
            return false;
        }
    }

    private void audit(long actorId, long memberId, String action) {
        database.sql("""
            INSERT INTO audit_logs (actor_user_id, action, object_type, object_id, outcome)
            VALUES (:actorId, :action, 'MEMBER', :memberId, 'SUCCESS')
            """).param("actorId", actorId).param("action", action).param("memberId", memberId).update();
    }

    private static void requireOwnOrOperator(PhaseActor actor, MemberDirectory.Identity member) {
        if (!actor.isOperator() && !(actor.has("ROLE_MEMBER") && member.ownedBy(actor.userId()))) {
            throw MemberDirectory.notFound();
        }
    }

    private LocalDate today() {
        return LocalDate.now(clock.withZone(MemberDirectory.CLUB_ZONE));
    }

    private static String escapeLike(String text) {
        return text.toLowerCase(Locale.ROOT).replace("!", "!!").replace("%", "!%").replace("_", "!_");
    }

    private static String trim(String text) {
        return text == null || text.isBlank() ? null : text.strip();
    }

    private static ApiException invalid(String message) {
        return new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "VALIDATION_ERROR", message);
    }

    private static ApiException forbidden() {
        return new ApiException(HttpStatus.FORBIDDEN, "FORBIDDEN", "Bạn không có quyền sửa thông tin này.");
    }
}
