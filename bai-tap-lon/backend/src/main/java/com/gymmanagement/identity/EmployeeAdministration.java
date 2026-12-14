package com.gymmanagement.identity;

import static com.gymmanagement.common.SqlWrite.insert;
import static com.gymmanagement.identity.StaffDirectory.ROLE_FILTER;
import static com.gymmanagement.identity.StaffDirectory.ROLE_SCOPE;

import com.fasterxml.jackson.databind.node.ObjectNode;
import com.gymmanagement.common.PageResponse;
import com.gymmanagement.common.PhaseActor;
import com.gymmanagement.identity.StaffAdministrationDtos.AccountRole;
import com.gymmanagement.identity.StaffAdministrationDtos.EmployeeCreate;
import com.gymmanagement.identity.StaffAdministrationDtos.EmployeePatch;
import com.gymmanagement.identity.StaffAdministrationDtos.EmployeeStatus;
import com.gymmanagement.identity.StaffAdministrationDtos.EmployeeSummary;
import com.gymmanagement.membership.ClubHours;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Locale;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class EmployeeAdministration {

    private static final String JOIN = " FROM employees e JOIN users u ON u.id=e.user_id ";
    private static final String SELECT = """
        SELECT e.id,e.user_id,e.code,u.display_name,u.email,e.phone,e.job_title,e.hired_on,
               e.status,u.status AS account_status
        """;

    private final JdbcClient db;
    private final StaffDirectory directory;
    private final IdentityAudit audit;
    private final Clock clock;

    EmployeeAdministration(JdbcClient db, StaffDirectory directory, IdentityAudit audit, Clock clock) {
        this.db = db;
        this.directory = directory;
        this.audit = audit;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public PageResponse<EmployeeSummary> list(PhaseActor actor, String query, EmployeeStatus status, AccountRole role,
                                              int page, int size) {
        int offset = PageResponse.offset(page, size);
        String where = JOIN + """
            WHERE (:term IS NULL OR LOWER(e.code) LIKE :term ESCAPE '!' OR LOWER(u.display_name) LIKE :term ESCAPE '!'
                OR LOWER(u.email) LIKE :term ESCAPE '!' OR e.phone LIKE :term ESCAPE '!')
            AND ((:status IS NULL AND e.status<>'ARCHIVED') OR e.status=:status) AND
            """ + ROLE_SCOPE + " AND " + ROLE_FILTER;
        String term = StaffDirectory.searchPattern(query);
        String statusCode = status == null ? null : status.name();
        String roleCode = role == null ? null : role.name();
        boolean admin = actor.has("ROLE_ADMIN");
        long total = filters(db.sql("SELECT COUNT(*) " + where), term, statusCode, roleCode, admin)
            .query(Long.class).single();
        var results = filters(db.sql(SELECT + where + " ORDER BY u.display_name,e.id LIMIT :limit OFFSET :offset"),
                term, statusCode, roleCode, admin)
            .param("limit", size).param("offset", offset).query(EmployeeAdministration::row).list()
            .stream().map(this::summary).toList();
        return PageResponse.of(results, page, size, total);
    }

    @Transactional(readOnly = true)
    public EmployeeSummary find(long id, PhaseActor actor) {
        Row employee = row(id);
        directory.requireManageable(employee.userId(), actor.has("ROLE_ADMIN"));
        return summary(employee);
    }

    @Transactional
    public EmployeeSummary create(EmployeeCreate input, PhaseActor actor) {
        boolean admin = directory.lockAdministratorScope(actor);
        long userId = input.userId();
        directory.lock(userId);
        directory.requireManageable(userId, admin);
        if (directory.roles(userId).stream().noneMatch(role -> role != AccountRole.MEMBER)) {
            throw StaffDirectory.invalid("Cần tài khoản có vai trò nhân sự để tạo hồ sơ.");
        }
        var values = new EmployeePatch(input.code(), input.phone(), input.jobTitle(), input.hiredOn(),
            input.status() == null ? EmployeeStatus.ACTIVE : input.status());
        validate(values);
        long id;
        try {
            id = insert(bind(db.sql("""
                INSERT INTO employees(user_id,code,phone,job_title,hired_on,status)
                VALUES (:userId,:code,:phone,:jobTitle,:hiredOn,:status)
                """), values).param("userId", userId));
        } catch (DuplicateKeyException duplicate) {
            throw StaffDirectory.conflict("DUPLICATE_RESOURCE", "Mã nhân viên hoặc hồ sơ cho tài khoản đã tồn tại.");
        }
        audit.record(actor.userId(), "EMPLOYEE_CREATED", "EMPLOYEE", id);
        return summary(row(id));
    }

    @Transactional
    public EmployeeSummary update(long id, ObjectNode changes, PhaseActor actor) {
        Row current = lock(id, actor);
        if (current.status() == EmployeeStatus.ARCHIVED) {
            throw StaffDirectory.conflict("ILLEGAL_TRANSITION", "Hồ sơ nhân viên đã lưu trữ.");
        }
        var values = directory.patch(changes, new EmployeePatch(current.code(), current.phone(), current.jobTitle(),
            current.hiredOn(), current.status()), EmployeePatch.class);
        validate(values);
        try {
            bind(db.sql("""
                UPDATE employees SET code=:code,phone=:phone,job_title=:jobTitle,hired_on=:hiredOn,status=:status
                WHERE id=:id
                """), values).param("id", id).update();
        } catch (DuplicateKeyException duplicate) {
            throw StaffDirectory.conflict("DUPLICATE_RESOURCE", "Mã nhân viên đã được sử dụng.");
        }
        audit.record(actor.userId(), "EMPLOYEE_UPDATED", "EMPLOYEE", id);
        return summary(row(id));
    }

    @Transactional
    public void archive(long id, PhaseActor actor) {
        if (lock(id, actor).status() == EmployeeStatus.ARCHIVED) {
            return;
        }
        db.sql("UPDATE employees SET status='ARCHIVED' WHERE id=:id").param("id", id).update();
        audit.record(actor.userId(), "EMPLOYEE_ARCHIVED", "EMPLOYEE", id);
    }

    private Row lock(long id, PhaseActor actor) {
        boolean admin = directory.lockAdministratorScope(actor);
        Row current = row(id);
        directory.lock(current.userId());
        directory.requireManageable(current.userId(), admin);
        db.sql("SELECT id FROM employees WHERE id=:id FOR UPDATE").param("id", id)
            .query(Long.class).optional().orElseThrow(StaffDirectory::missing);
        return row(id);
    }

    private Row row(long id) {
        return db.sql(SELECT + JOIN + " WHERE e.id=:id").param("id", id)
            .query(EmployeeAdministration::row).optional().orElseThrow(StaffDirectory::missing);
    }

    private static Row row(ResultSet rs, int ignored) throws SQLException {
        return new Row(rs.getLong("id"), rs.getLong("user_id"), rs.getString("code"), rs.getString("display_name"),
            rs.getString("email"), rs.getString("phone"), rs.getString("job_title"), rs.getObject("hired_on", LocalDate.class),
            EmployeeStatus.valueOf(rs.getString("status")), "ACTIVE".equals(rs.getString("account_status")));
    }

    private EmployeeSummary summary(Row row) {
        return new EmployeeSummary(Long.toString(row.id()), Long.toString(row.userId()), row.code(), row.name(),
            row.email(), row.phone(), row.jobTitle(), row.hiredOn(), row.status(), directory.roles(row.userId()),
            row.accountActive());
    }

    private void validate(EmployeePatch data) {
        if (data.status() == EmployeeStatus.ARCHIVED) {
            throw StaffDirectory.invalid("Dùng thao tác lưu trữ để kết thúc hồ sơ nhân viên.");
        }
        if (data.hiredOn().isBefore(LocalDate.of(1900, 1, 1))
                || data.hiredOn().isAfter(LocalDate.now(clock.withZone(ClubHours.ZONE)))) {
            throw StaffDirectory.invalid("Ngày vào làm phải từ năm 1900 đến hôm nay.");
        }
    }

    private static JdbcClient.StatementSpec bind(JdbcClient.StatementSpec sql, EmployeePatch values) {
        return sql.param("code", values.code().toUpperCase(Locale.ROOT)).param("phone", values.phone())
            .param("jobTitle", values.jobTitle() == null || values.jobTitle().isBlank() ? null : values.jobTitle().strip())
            .param("hiredOn", values.hiredOn()).param("status", values.status().name());
    }

    private static JdbcClient.StatementSpec filters(JdbcClient.StatementSpec sql, String term, String status,
                                                    String role, boolean admin) {
        return sql.param("term", term).param("status", status).param("role", role).param("admin", admin);
    }

    private record Row(long id, long userId, String code, String name, String email, String phone, String jobTitle,
                       LocalDate hiredOn, EmployeeStatus status, boolean accountActive) {}
}
