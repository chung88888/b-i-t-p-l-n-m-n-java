package com.gymmanagement.identity;

import static com.gymmanagement.common.SqlWrite.insert;
import static com.gymmanagement.identity.StaffDirectory.ROLE_FILTER;
import static com.gymmanagement.identity.StaffDirectory.ROLE_SCOPE;

import com.fasterxml.jackson.databind.node.ObjectNode;
import com.gymmanagement.common.PageResponse;
import com.gymmanagement.common.PhaseActor;
import com.gymmanagement.identity.StaffAdministrationDtos.AccountRole;
import com.gymmanagement.identity.StaffAdministrationDtos.UserCreate;
import com.gymmanagement.identity.StaffAdministrationDtos.UserPatch;
import com.gymmanagement.identity.StaffAdministrationDtos.UserSummary;
import java.time.Clock;
import java.util.Set;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class UserAdministration {

    private final JdbcClient db;
    private final StaffDirectory directory;
    private final AccountCredentials credentials;
    private final IdentityAudit audit;
    private final PasswordEncoder passwordEncoder;
    private final Clock clock;

    UserAdministration(JdbcClient db, StaffDirectory directory, AccountCredentials credentials, IdentityAudit audit,
                       PasswordEncoder passwordEncoder, Clock clock) {
        this.db = db;
        this.directory = directory;
        this.credentials = credentials;
        this.audit = audit;
        this.passwordEncoder = passwordEncoder;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public PageResponse<UserSummary> list(PhaseActor actor, String term, AccountRole role, Boolean active,
                                         int page, int size) {
        int offset = PageResponse.offset(page, size);
        String where = """
            FROM users u WHERE (:term IS NULL OR LOWER(u.display_name) LIKE :term ESCAPE '!'
                                               OR LOWER(u.email) LIKE :term ESCAPE '!')
              AND (:status IS NULL OR u.status=:status) AND
            """ + ROLE_SCOPE + " AND " + ROLE_FILTER;
        String pattern = StaffDirectory.searchPattern(term);
        String status = active == null ? null : active ? "ACTIVE" : "DISABLED";
        String roleCode = role == null ? null : role.name();
        boolean admin = actor.has("ROLE_ADMIN");
        long count = filters(db.sql("SELECT COUNT(*) " + where), pattern, status, roleCode, admin)
            .query(Long.class).single();
        var records = filters(db.sql("SELECT u.id,u.display_name,u.email,u.status " + where
                    + " ORDER BY u.display_name,u.id LIMIT :limit OFFSET :offset"), pattern, status, roleCode, admin)
            .param("limit", size).param("offset", offset).query(StaffDirectory::account).list()
            .stream().map(directory::summary).toList();
        return PageResponse.of(records, page, size, count);
    }

    @Transactional(readOnly = true)
    public UserSummary find(long id, PhaseActor actor) {
        var account = directory.find(id);
        directory.requireManageable(id, actor.has("ROLE_ADMIN"));
        return directory.summary(account);
    }

    @Transactional
    public UserSummary create(UserCreate input, PhaseActor actor) {
        AuthService.checkPasswordLength(input.password());
        boolean admin = directory.lockAdministratorScope(actor);
        if (input.roles().contains(AccountRole.MEMBER)) {
            throw StaffDirectory.invalid("Tài khoản hội viên được tạo qua quy trình đăng ký hội viên.");
        }
        requireAssignable(input.roles(), admin);
        String email = AuthService.normalizeEmail(input.email());
        long id;
        try {
            id = insert(db.sql("""
                INSERT INTO users(email,password_hash,display_name,status,token_version)
                VALUES (:email,:hash,:name,'ACTIVE',0)
                """).param("email", email).param("hash", passwordEncoder.encode(input.password()))
                .param("name", input.fullName().strip()));
        } catch (DuplicateKeyException duplicate) {
            throw StaffDirectory.conflict("DUPLICATE_RESOURCE", "Email đã được đăng ký.");
        }
        replaceRoles(id, input.roles());
        audit.record(actor.userId(), "USER_CREATED", "USER", id);
        return directory.summary(directory.find(id));
    }

    @Transactional
    public UserSummary update(long id, ObjectNode changes, PhaseActor actor) {
        boolean admin = directory.lockAdministratorScope(actor);
        var current = directory.lock(id);
        directory.requireManageable(id, admin);
        Set<AccountRole> oldRoles = Set.copyOf(directory.roles(id));
        UserPatch next = directory.patch(changes, new UserPatch(current.name(), oldRoles, current.active()), UserPatch.class);
        requireAssignable(next.roles(), admin);
        if (next.roles().contains(AccountRole.MEMBER) != oldRoles.contains(AccountRole.MEMBER)) {
            throw StaffDirectory.conflict("ILLEGAL_TRANSITION", "Quyền hội viên đi cùng hồ sơ hội viên liên kết.");
        }
        protectAdministrators(actor, current, oldRoles, next);
        boolean rolesChanged = !oldRoles.equals(next.roles());
        boolean revoke = rolesChanged || current.active() != next.isActive();
        String name = next.fullName().strip();
        if (!revoke && name.equals(current.name())) {
            return directory.summary(current);
        }
        db.sql("""
            UPDATE users SET display_name=:name,status=:status,token_version=token_version+:increment WHERE id=:id
            """).param("name", name).param("status", next.isActive() ? "ACTIVE" : "DISABLED")
            .param("increment", revoke ? 1 : 0).param("id", id).update();
        if (rolesChanged) {
            replaceRoles(id, next.roles());
            if (!next.roles().contains(AccountRole.STAFF)) {
                db.sql("DELETE FROM staff_task_grants WHERE user_id=:id").param("id", id).update();
            }
        }
        if (revoke) {
            credentials.revokeAll(id, clock.instant());
        }
        audit.record(actor.userId(), "USER_UPDATED", "USER", id);
        return directory.summary(directory.find(id));
    }

    private void protectAdministrators(PhaseActor actor, StaffDirectory.Account current,
                                       Set<AccountRole> roles, UserPatch next) {
        if (!roles.contains(AccountRole.ADMIN) || (next.isActive() && next.roles().contains(AccountRole.ADMIN))) {
            return;
        }
        if (current.id() == actor.userId()) {
            throw StaffDirectory.conflict("ADMIN_PROTECTED", "Quản trị viên không thể tự khóa hoặc gỡ quyền của mình.");
        }
        if (current.active() && db.sql("""
                SELECT COUNT(*) FROM users u JOIN user_roles ur ON ur.user_id=u.id JOIN roles r ON r.id=ur.role_id
                WHERE u.status='ACTIVE' AND r.code='ADMIN'
                """).query(Long.class).single() <= 1) {
            throw StaffDirectory.conflict("ADMIN_PROTECTED", "Cần giữ ít nhất một quản trị viên đang hoạt động.");
        }
    }

    private void replaceRoles(long id, Set<AccountRole> roles) {
        db.sql("DELETE FROM user_roles WHERE user_id=:id").param("id", id).update();
        for (AccountRole role : roles.stream().sorted().toList()) {
            db.sql("""
                INSERT INTO user_roles(user_id,role_id) SELECT :id,r.id FROM roles r WHERE r.code=:code
                """).param("id", id).param("code", role.name()).update();
        }
    }

    private static void requireAssignable(Set<AccountRole> roles, boolean admin) {
        if (!admin && !StaffDirectory.managerCanManage(roles)) {
            throw StaffDirectory.forbidden();
        }
    }

    private static JdbcClient.StatementSpec filters(JdbcClient.StatementSpec sql, String pattern, String status,
                                                    String role, boolean admin) {
        return sql.param("term", pattern).param("status", status).param("role", role).param("admin", admin);
    }
}
