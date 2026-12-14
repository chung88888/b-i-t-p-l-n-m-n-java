package com.gymmanagement.identity;

import com.gymmanagement.common.ApiException;
import com.gymmanagement.identity.StaffAdministrationDtos.AccountRole;
import java.time.Clock;
import java.util.List;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class StaffGrantsService {

    private final AccountRepository accounts;
    private final AccountCredentials credentials;
    private final IdentityProfiles profiles;
    private final IdentityAudit audit;
    private final JdbcClient database;
    private final Clock clock;

    StaffGrantsService(AccountRepository accounts, AccountCredentials credentials, IdentityProfiles profiles,
                       IdentityAudit audit, JdbcClient database, Clock clock) {
        this.accounts = accounts;
        this.credentials = credentials;
        this.profiles = profiles;
        this.audit = audit;
        this.database = database;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public GrantSummary get(long userId, boolean admin) {
        accounts.findById(userId).filter(StaffGrantsService::isStaff)
            .filter(account -> admin || StaffDirectory.managerCanManage(account.roles().stream()
                .map(role -> AccountRole.valueOf(role.code())).toList()))
            .orElseThrow(StaffGrantsService::staffNotFound);
        return summary(userId);
    }

    @Transactional
    public GrantSummary replace(long userId, Set<Capability> next, long actorId) {
        UserAccount account = accounts.lockById(userId).filter(StaffGrantsService::isStaff)
            .orElseThrow(StaffGrantsService::staffNotFound);
        if (!account.isActive()) {
            throw new ApiException(HttpStatus.CONFLICT, "USER_INACTIVE", "Tài khoản nhân viên đang bị vô hiệu hóa.");
        }
        List<String> sorted = next.stream().map(Capability::name).sorted().toList();
        if (profiles.staffPermissions(userId).equals(sorted)) {
            return new GrantSummary(Long.toString(userId), sorted);
        }

        database.sql("DELETE FROM staff_task_grants WHERE user_id = :userId").param("userId", userId).update();
        for (String capability : sorted) {
            database.sql("""
                INSERT INTO staff_task_grants (user_id, capability, granted_by_user_id)
                VALUES (:userId, :capability, :actorId)
                """).param("userId", userId).param("capability", capability).param("actorId", actorId).update();
        }
        credentials.revokeAll(userId, clock.instant());
        audit.record(actorId, "STAFF_TASK_GRANTS_CHANGED", "USER", userId);
        return new GrantSummary(Long.toString(userId), sorted);
    }

    private GrantSummary summary(long userId) {
        return new GrantSummary(Long.toString(userId), profiles.staffPermissions(userId));
    }

    private static boolean isStaff(UserAccount account) {
        return account.roles().stream().anyMatch(role -> role.code().equals("STAFF"));
    }

    private static ApiException staffNotFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "Không tìm thấy tài khoản nhân viên.");
    }

    enum Capability {
        CHECKIN_WRITE, INVENTORY_WRITE, POS_WRITE, FOOD_ORDERS_MANAGE, PAYMENTS_CONFIRM, HEALTH_RECORDS_WRITE
    }

    record GrantSummary(String userId, List<String> grants) {}
}
