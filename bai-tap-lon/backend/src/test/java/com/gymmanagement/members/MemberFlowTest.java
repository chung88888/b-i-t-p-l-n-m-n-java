package com.gymmanagement.members;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.gymmanagement.common.ApiException;
import com.gymmanagement.membership.EntitlementService;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:fitzone-member-tests;MODE=MySQL;DB_CLOSE_DELAY=-1",
    "spring.datasource.username=sa",
    "spring.datasource.password=",
    "spring.flyway.enabled=false",
    "spring.jpa.hibernate.ddl-auto=none"
})
@AutoConfigureMockMvc
@Sql({"/identity/schema.sql", "/members/schema.sql"})
class MemberFlowTest {

    private static final String API = "/api/v1/";
    private static final String MEMBERS = API + "members";
    private static final String PASSWORD = "DemoMember-Test-2026";

    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper json;
    @Autowired private JdbcClient database;
    @MockitoBean private EntitlementService entitlements;

    @DynamicPropertySource
    static void secrets(DynamicPropertyRegistry registry) {
        String jwtKey = randomKey();
        String healthKey = randomKey();
        registry.add("app.security.jwt-secret", () -> jwtKey);
        registry.add("app.health.encryption-key", () -> healthKey);
    }

    @Test
    void managerCanCreateSearchUpdateAndArchiveMember() throws Exception {
        String manager = "Bearer " + createUser("manager@example.test", "MANAGER", false);
        String response = mvc.perform(post(MEMBERS).header("Authorization", manager)
                .contentType("application/json")
                .content("""
                    {"fullName":"Hội viên tra cứu","phone":"0901234567","address":"Bình Thạnh"}
                    """))
            .andExpect(status().isCreated()).andExpect(jsonPath("$.data.status").value("ACTIVE"))
            .andReturn().getResponse().getContentAsString();
        String id = json.readTree(response).path("data").path("id").asText();
        mvc.perform(patch(MEMBERS + "/" + id).header("Authorization", manager)
                .contentType("application/json").content("{\"birthDate\":\"0100-01-01\"}"))
            .andExpect(status().isUnprocessableEntity());
        mvc.perform(get(MEMBERS).queryParam("q", "0901234567").queryParam("sortBy", "fullName")
                .header("Authorization", manager))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.pagination.totalItems").value(1))
            .andExpect(jsonPath("$.data[0].id").value(id));
        mvc.perform(patch(MEMBERS + "/" + id).header("Authorization", manager)
                .contentType("application/json").content("{\"address\":null,\"status\":\"DISABLED\"}"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.status").value("DISABLED"))
            .andExpect(jsonPath("$.data.address").isEmpty());
        mvc.perform(delete(MEMBERS + "/" + id).header("Authorization", manager)).andExpect(status().isNoContent());
        mvc.perform(get(MEMBERS).queryParam("q", "0901234567").queryParam("status", "ARCHIVED")
                .header("Authorization", manager))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data[0].status").value("ARCHIVED"));
    }

    @Test
    void memberWithPartiallyPaidMembershipCannotBeDisabledOrArchived() throws Exception {
        String manager = "Bearer " + createUser("manager@example.test", "MANAGER", false);
        String email = "unsettled@example.test";
        createUser(email, "MEMBER", true);
        long memberId = memberId(email);
        long membershipId = seedMembership(memberId);
        database.sql("UPDATE member_memberships SET status = 'PENDING_PAYMENT' WHERE id = :id")
            .param("id", membershipId).update();
        long transaction = com.gymmanagement.common.SqlWrite.insert(database.sql("""
            INSERT INTO membership_transactions (membership_id) VALUES (:id)
            """).param("id", membershipId));
        database.sql("INSERT INTO invoices (membership_transaction_id, status) VALUES (:id, 'PARTIALLY_PAID')")
            .param("id", transaction).update();

        String path = MEMBERS + "/" + memberId;
        mvc.perform(delete(path).header("Authorization", manager))
            .andExpect(status().isConflict()).andExpect(jsonPath("$.error.code").value("MEMBER_HAS_UNSETTLED_PAYMENT"));
        mvc.perform(patch(path).header("Authorization", manager)
                .contentType("application/json").content("{\"status\":\"DISABLED\"}"))
            .andExpect(status().isConflict());
        mvc.perform(get(path).header("Authorization", manager))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.status").value("ACTIVE"));
    }

    @Test
    void memberCanOnlyChangePermittedFieldsOnOwnRecord() throws Exception {
        String email = "self@example.test";
        String member = "Bearer " + createUser(email, "MEMBER", true);
        createUser("other@example.test", "MEMBER", true);
        String ownPath = MEMBERS + "/" + memberId(email);
        mvc.perform(patch(ownPath).header("Authorization", member)
                .contentType("application/json").content("{\"fullName\":\"Tên đã đổi\"}"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.fullName").value("Tên đã đổi"));
        mvc.perform(patch(ownPath).header("Authorization", member)
                .contentType("application/json").content("{\"status\":\"DISABLED\"}"))
            .andExpect(status().isForbidden());
        mvc.perform(get(MEMBERS + "/" + memberId("other@example.test")).header("Authorization", member))
            .andExpect(status().isNotFound());
        mvc.perform(get(MEMBERS).header("Authorization", member)).andExpect(status().isForbidden());
    }

    @Test
    void healthDataIsEncryptedAndAssignedTrainerReceivesMeasurementsOnly() throws Exception {
        String manager = "Bearer " + createUser("manager@example.test", "MANAGER", false);
        String memberEmail = "health@example.test";
        String member = "Bearer " + createUser(memberEmail, "MEMBER", true);
        String trainerEmail = "trainer@example.test";
        String trainer = "Bearer " + createUser(trainerEmail, "TRAINER", false);
        long memberId = memberId(memberEmail);
        database.sql("INSERT INTO trainers (user_id) VALUES (:userId)")
            .param("userId", userId(trainerEmail)).update();
        String path = MEMBERS + "/" + memberId + "/health-records";
        mvc.perform(get(path).header("Authorization", trainer)).andExpect(status().isNotFound());
        database.sql("""
            INSERT INTO trainer_assignments (trainer_id, member_id, starts_on)
            SELECT id, :memberId, DATE '2020-01-01' FROM trainers WHERE user_id = :trainerUserId
            """).param("memberId", memberId).param("trainerUserId", userId(trainerEmail)).update();

        String notes = "demo-controlled-health-note";
        mvc.perform(post(path).header("Authorization", manager).contentType("application/json")
                .content(json.writeValueAsString(Map.of("measuredAt", "2025-01-02T03:04:05Z",
                    "weightKg", 65.5, "healthNotes", notes))))
            .andExpect(status().isCreated()).andExpect(jsonPath("$.data.healthNotes").value(notes));
        assertThat(database.sql("SELECT encrypted_payload FROM health_records")
            .query((row, index) -> new String(row.getBytes(1), java.nio.charset.StandardCharsets.UTF_8)).single())
            .doesNotContain(notes);
        mvc.perform(get(path).header("Authorization", trainer)).andExpect(status().isOk())
            .andExpect(jsonPath("$.data[0].weightKg").value(65.5))
            .andExpect(jsonPath("$.data[0].healthNotes").doesNotExist());
        mvc.perform(get(path).header("Authorization", member)).andExpect(status().isOk())
            .andExpect(jsonPath("$.data[0].healthNotes").value(notes));
    }

    @Test
    void qrCheckinIsAtomicAndRepeatRequestsNeverCreateAnExtraVisit() throws Exception {
        String member = "Bearer " + createUser("qr@example.test", "MEMBER", true);
        String manager = "Bearer " + createUser("door-manager@example.test", "MANAGER", false);
        String staff = "Bearer " + createUser("no-credential@example.test", "STAFF", false);
        long memberId = memberId("qr@example.test");
        long membershipId = seedMembership(memberId);
        when(entitlements.require(eq(memberId), eq("GYM"), any(), any()))
            .thenThrow(new ApiException(HttpStatus.CONFLICT, "MEMBERSHIP_FROZEN", "Đang bảo lưu."))
            .thenReturn(membershipId);

        String issued = mvc.perform(post(MEMBERS + "/" + memberId + "/checkin-credentials")
                .header("Authorization", member))
            .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        String qr = json.readTree(issued).path("data").path("qrPayload").asText();
        String key = UUID.randomUUID().toString();
        assertThat(database.sql("SELECT token_hash FROM checkin_credentials").query(String.class).single())
            .hasSize(64).isNotEqualTo(qr);
        checkin(staff, key, qr, "DEMO_QR").andExpect(status().isForbidden());
        checkin(manager, key, qr, "DEMO_QR").andExpect(status().isConflict())
            .andExpect(jsonPath("$.error.code").value("MEMBERSHIP_FROZEN"));
        assertThat(database.sql("""
            SELECT outcome FROM audit_logs WHERE action = 'CHECKIN_DENIED' AND actor_user_id = :actor
            """).param("actor", userId("door-manager@example.test")).query(String.class).single())
            .isEqualTo("MEMBERSHIP_FROZEN");
        assertThat(database.sql("SELECT COUNT(*) FROM checkins").query(Long.class).single()).isZero();
        assertThat(database.sql("SELECT COUNT(*) FROM checkin_credentials WHERE used_at IS NOT NULL")
            .query(Long.class).single()).isZero();

        String success = checkin(manager, key, qr, "DEMO_QR").andExpect(status().isCreated())
            .andExpect(jsonPath("$.data.membershipId").value(Long.toString(membershipId)))
            .andReturn().getResponse().getContentAsString();
        checkin(manager, key, qr, "DEMO_QR").andExpect(status().isCreated())
            .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.content().string(success));
        checkin(manager, UUID.randomUUID().toString(), qr, "DEMO_QR").andExpect(status().isConflict())
            .andExpect(jsonPath("$.error.code").value("INVALID_CHECKIN_CREDENTIAL"));
        checkin(manager, key, "OTHER", "MEMBER_CODE").andExpect(status().isConflict())
            .andExpect(jsonPath("$.error.code").value("IDEMPOTENCY_CONFLICT"));
        mvc.perform(get(MEMBERS + "/" + memberId + "/checkins").header("Authorization", member))
            .andExpect(status().isOk()).andExpect(jsonPath("$.pagination.totalItems").value(1));
        mvc.perform(get(MEMBERS + "/" + memberId + "/checkins").header("Authorization", staff))
            .andExpect(status().isForbidden());
    }

    @Test
    void operatorCanCheckInByMemberCodeAndFilterHistory() throws Exception {
        createUser("code@example.test", "MEMBER", true);
        String manager = "Bearer " + createUser("manager@example.test", "MANAGER", false);
        long memberId = memberId("code@example.test");
        long membershipId = seedMembership(memberId);
        when(entitlements.require(eq(memberId), eq("GYM"), any(), any())).thenReturn(membershipId);
        String code = database.sql("SELECT code FROM members WHERE id = :id").param("id", memberId)
            .query(String.class).single();
        checkin(manager, UUID.randomUUID().toString(), code.toLowerCase(java.util.Locale.ROOT), "MEMBER_CODE")
            .andExpect(status().isCreated()).andExpect(jsonPath("$.data.memberCode").value(code));
        mvc.perform(get(API + "checkins").header("Authorization", manager).queryParam("memberId", Long.toString(memberId)))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data[0].method").value("MEMBER_CODE"));
    }

    private long seedMembership(long memberId) {
        long planId = com.gymmanagement.common.SqlWrite.insert(database.sql("INSERT INTO membership_plans DEFAULT VALUES"));
        return com.gymmanagement.common.SqlWrite.insert(database.sql("""
            INSERT INTO member_memberships (member_id, plan_id) VALUES (:memberId, :planId)
            """).param("memberId", memberId).param("planId", planId));
    }

    private org.springframework.test.web.servlet.ResultActions checkin(String bearer, String key,
        String credential, String method) throws Exception {
        return mvc.perform(post(API + "checkins").header("Authorization", bearer).header("Idempotency-Key", key)
            .contentType("application/json").content(json.writeValueAsString(
                Map.of("credential", credential, "method", method))));
    }

    private String createUser(String email, String role, boolean member) throws Exception {
        mvc.perform(post(API + "auth/register").contentType("application/json")
                .content(json.writeValueAsString(Map.of("fullName", "Người kiểm thử", "email", email,
                    "phone", "0900000000", "password", PASSWORD))))
            .andExpect(status().isCreated());
        long user = userId(email);
        if (!member) {
            database.sql("DELETE FROM members WHERE user_id = :user").param("user", user).update();
        }
        if (!role.equals("MEMBER")) {
            database.sql("""
                UPDATE user_roles SET role_id = (SELECT id FROM roles WHERE code = :role) WHERE user_id = :user
                """).param("user", user).param("role", role).update();
        }
        String response = mvc.perform(post(API + "auth/login").contentType("application/json")
                .content(json.writeValueAsString(Map.of("email", email, "password", PASSWORD))))
            .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return json.readTree(response).path("data").path("accessToken").asText();
    }

    private long userId(String email) {
        return database.sql("SELECT id FROM users WHERE email = :email").param("email", email)
            .query(Long.class).single();
    }

    private long memberId(String email) {
        return database.sql("SELECT id FROM members WHERE email = :email").param("email", email)
            .query(Long.class).single();
    }

    private static String randomKey() {
        byte[] key = new byte[32];
        new SecureRandom().nextBytes(key);
        return Base64.getEncoder().encodeToString(key);
    }
}
