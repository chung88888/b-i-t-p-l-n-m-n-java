package com.gymmanagement.identity;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.gymmanagement.common.ApiException;
import com.gymmanagement.common.PhaseActor;
import com.gymmanagement.identity.StaffAdministrationDtos.AccountRole;
import com.gymmanagement.identity.StaffAdministrationDtos.UserSummary;
import jakarta.validation.Validator;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Locale;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class StaffDirectory {

    static final String ROLE_SCOPE = """
        (:admin=TRUE OR (
            EXISTS(SELECT 1 FROM user_roles ur WHERE ur.user_id=u.id)
            AND NOT EXISTS(
                SELECT 1 FROM user_roles ur JOIN roles r ON r.id=ur.role_id
                WHERE ur.user_id=u.id AND r.code NOT IN ('STAFF','TRAINER')
            )
        ))
        """;
    static final String ROLE_FILTER = """
        (:role IS NULL OR EXISTS(
            SELECT 1 FROM user_roles ur JOIN roles r ON r.id=ur.role_id WHERE ur.user_id=u.id AND r.code=:role
        ))
        """;

    private final JdbcClient db;
    private final ObjectMapper json;
    private final Validator validator;

    StaffDirectory(JdbcClient db, ObjectMapper json, Validator validator) {
        this.db = db;
        this.json = json;
        this.validator = validator;
    }

    Account find(long id) {
        return db.sql("SELECT id,display_name,email,status FROM users WHERE id=:id")
            .param("id", id).query(StaffDirectory::account).optional().orElseThrow(StaffDirectory::missing);
    }

    Account lock(long id) {
        return db.sql("SELECT id,display_name,email,status FROM users WHERE id=:id FOR UPDATE")
            .param("id", id).query(StaffDirectory::account).optional().orElseThrow(StaffDirectory::missing);
    }

    static Account account(ResultSet row, int ignored) throws SQLException {
        return new Account(row.getLong("id"), row.getString("display_name"), row.getString("email"),
            "ACTIVE".equals(row.getString("status")));
    }

    List<AccountRole> roles(long id) {
        return db.sql("""
            SELECT r.code FROM user_roles ur JOIN roles r ON r.id=ur.role_id
            WHERE ur.user_id=:id ORDER BY r.code
            """).param("id", id).query((row, ignored) -> AccountRole.valueOf(row.getString(1))).list();
    }

    UserSummary summary(Account account) {
        return new UserSummary(Long.toString(account.id()), account.name(), account.email(), roles(account.id()),
            account.active());
    }

    boolean lockAdministratorScope(PhaseActor actor) {
        // Serialize administrative writes and verify the caller after acquiring the lock.
        db.sql("SELECT id FROM roles WHERE code='ADMIN' FOR UPDATE").query(Long.class).single();
        var account = find(actor.userId());
        var liveRoles = roles(account.id());
        if (!account.active() || !actor.managesClub()) {
            throw forbidden();
        }
        if (actor.has("ROLE_ADMIN") && liveRoles.contains(AccountRole.ADMIN)) {
            return true;
        }
        if (actor.has("ROLE_MANAGER") && liveRoles.contains(AccountRole.MANAGER)) {
            return false;
        }
        throw forbidden();
    }

    void requireManageable(long target, boolean admin) {
        if (!admin && !managerCanManage(roles(target))) {
            throw missing();
        }
    }

    static boolean managerCanManage(java.util.Collection<AccountRole> roles) {
        return !roles.isEmpty() && roles.stream()
            .allMatch(role -> role == AccountRole.STAFF || role == AccountRole.TRAINER);
    }

    <T> T patch(ObjectNode fields, T current, Class<T> type) {
        ObjectNode merged = json.valueToTree(current);
        var input = fields.fields();
        while (input.hasNext()) {
            var field = input.next();
            if (!merged.has(field.getKey())) {
                throw invalid("Trường không hỗ trợ cập nhật.");
            }
            merged.set(field.getKey(), field.getValue());
        }
        try {
            T result = json.treeToValue(merged, type);
            var violations = validator.validate(result);
            if (!violations.isEmpty()) {
                throw invalid("Giá trị " + violations.iterator().next().getPropertyPath() + " không hợp lệ.");
            }
            return result;
        } catch (JsonProcessingException malformed) {
            throw invalid("Nội dung cập nhật không hợp lệ.");
        }
    }

    static String searchPattern(String term) {
        if (term == null || term.isBlank()) {
            return null;
        }
        if (term.length() > 254) {
            throw invalid("Từ khóa tìm kiếm quá dài.");
        }
        return "%" + term.strip().toLowerCase(Locale.ROOT).replace("!", "!!").replace("%", "!%").replace("_", "!_") + "%";
    }

    static ApiException missing() {
        return new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "Không tìm thấy hồ sơ trong phạm vi quản lý.");
    }

    static ApiException forbidden() {
        return new ApiException(HttpStatus.FORBIDDEN, "FORBIDDEN", "Bạn không có quyền thực hiện thao tác này.");
    }

    static ApiException invalid(String text) {
        return new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "VALIDATION_ERROR", text);
    }

    static ApiException conflict(String code, String text) {
        return new ApiException(HttpStatus.CONFLICT, code, text);
    }

    record Account(long id, String name, String email, boolean active) {}
}
