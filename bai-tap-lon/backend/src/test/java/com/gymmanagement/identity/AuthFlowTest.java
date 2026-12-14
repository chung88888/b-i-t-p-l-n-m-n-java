package com.gymmanagement.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:fitzone-identity-tests;MODE=MySQL;DB_CLOSE_DELAY=-1",
    "spring.datasource.username=sa",
    "spring.datasource.password=",
    "spring.flyway.enabled=false",
    "spring.jpa.hibernate.ddl-auto=none"
})
@AutoConfigureMockMvc
@Sql("/identity/schema.sql")
class AuthFlowTest {
    private static final String AUTH = "/api/v1/auth";
    private static final String EMAIL = "demo-member@example.test";
    private static final String ORIGINAL_PASSWORD = "First-Demo-Pass-179";
    private static final String NEW_PASSWORD = "New-Demo-Pass-529";

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcClient database;

    @DynamicPropertySource
    static void jwtSecret(DynamicPropertyRegistry registry) {
        byte[] key = new byte[32];
        new SecureRandom().nextBytes(key);
        String encoded = Base64.getEncoder().encodeToString(key);
        registry.add("app.security.jwt-secret", () -> encoded);
    }

    @Test
    void publicRegistrationCreatesMemberProfileAndBcryptCredentialEvenWhenPrivilegedRoleIsSent() throws Exception {
        register("DEMO-member@example.test")
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.data.roles[0]").value("MEMBER"))
            .andExpect(jsonPath("$.data.memberId").isString())
            .andExpect(jsonPath("$.data.passwordHash").doesNotExist());
        String hash = database.sql("SELECT password_hash FROM users WHERE email = :email")
            .param("email", EMAIL).query(String.class).single();
        assertThat(hash).startsWith("$2").doesNotContain(ORIGINAL_PASSWORD);
        assertThat(database.sql("SELECT COUNT(*) FROM members WHERE email = :email")
            .param("email", EMAIL).query(Long.class).single()).isEqualTo(1L);
        register(EMAIL).andExpect(status().isConflict());
    }

    @Test
    void signedTokenAuthenticatesCurrentUserAndRevokedTokenReturnsUnauthorized() throws Exception {
        register(EMAIL).andExpect(status().isCreated());
        String token = login(ORIGINAL_PASSWORD);
        mvc.perform(get(AUTH + "/me").header("Authorization", "Bearer " + token))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.email").value(EMAIL));
        mvc.perform(post(AUTH + "/logout").header("Authorization", "Bearer " + token))
            .andExpect(status().isNoContent());
        mvc.perform(get(AUTH + "/me").header("Authorization", "Bearer " + token))
            .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.error.code").exists());
    }

    @Test
    void passwordChangeRevokesAllSessionsAndRejectsPreviousPassword() throws Exception {
        register(EMAIL).andExpect(status().isCreated());
        String firstToken = login(ORIGINAL_PASSWORD);
        String secondToken = login(ORIGINAL_PASSWORD);
        mvc.perform(post(AUTH + "/password-changes").header("Authorization", "Bearer " + firstToken)
                .contentType("application/json").content(json.writeValueAsString(
                    Map.of("currentPassword", ORIGINAL_PASSWORD, "newPassword", NEW_PASSWORD))))
            .andExpect(status().isNoContent());
        mvc.perform(get(AUTH + "/me").header("Authorization", "Bearer " + secondToken))
            .andExpect(status().isUnauthorized());
        mvc.perform(post(AUTH + "/login")
                .contentType("application/json").content(credentials(ORIGINAL_PASSWORD)))
            .andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.error.code").value("INVALID_CREDENTIALS"));
        assertThat(login(NEW_PASSWORD)).isNotBlank();
    }

    @Test
    void validatesRegistrationAndProtectsPrivateEndpoints() throws Exception {
        mvc.perform(post(AUTH + "/register").contentType("application/json")
                .content("""
                    {"fullName":"","email":"incorrect","phone":"abc","password":"short"}
                    """))
            .andExpect(status().isUnprocessableEntity())
            .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"));
        mvc.perform(get(AUTH + "/me")).andExpect(status().isUnauthorized());
    }

    @Test
    void grantsAOneTimeResetOnlyFromVerifiedCounterWorkflow() throws Exception {
        register(EMAIL).andExpect(status().isCreated());
        register("admin@example.test").andExpect(status().isCreated());
        replaceRole("admin@example.test", "ADMIN");
        String memberToken = login(ORIGINAL_PASSWORD);
        String adminToken = login("admin@example.test", ORIGINAL_PASSWORD);

        String response = mvc.perform(post(AUTH + "/password-reset-requests")
                .contentType("application/json").content(json.writeValueAsString(Map.of("email", EMAIL))))
            .andExpect(status().isAccepted()).andReturn().getResponse().getContentAsString();
        mvc.perform(post(AUTH + "/password-reset-requests")
                .contentType("application/json").content("{\"email\":\"unknown@example.test\"}"))
            .andExpect(status().isAccepted())
            .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.content().string(response));
        long requestId = database.sql("SELECT id FROM password_reset_requests").query(Long.class).single();
        String grantPath = "/api/v1/password-reset-requests/" + requestId + "/grants";
        mvc.perform(post(grantPath).header("Authorization", "Bearer " + memberToken))
            .andExpect(status().isForbidden());
        String grant = mvc.perform(post(grantPath).header("Authorization", "Bearer " + adminToken))
            .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        String resetToken = json.readTree(grant).path("data").path("resetToken").asText();
        String input = json.writeValueAsString(Map.of("resetToken", resetToken, "newPassword", NEW_PASSWORD));
        mvc.perform(post(AUTH + "/password-resets").contentType("application/json").content(input))
            .andExpect(status().isNoContent());
        mvc.perform(post(AUTH + "/password-resets").contentType("application/json").content(input))
            .andExpect(status().isUnprocessableEntity());
        mvc.perform(get(AUTH + "/me").header("Authorization", "Bearer " + memberToken))
            .andExpect(status().isUnauthorized());
        assertThat(login(NEW_PASSWORD)).isNotBlank();
    }

    @Test
    void grantingStaffPermissionRequiresAdminAndRevokesExistingSession() throws Exception {
        register("staff@example.test").andExpect(status().isCreated());
        register("admin@example.test").andExpect(status().isCreated());
        replaceRole("staff@example.test", "STAFF");
        replaceRole("admin@example.test", "ADMIN");
        String staffToken = login("staff@example.test", ORIGINAL_PASSWORD);
        String adminToken = login("admin@example.test", ORIGINAL_PASSWORD);
        long staffId = userId("staff@example.test");
        String grantPath = "/api/v1/users/" + staffId + "/staff-task-grants";
        String body = json.writeValueAsString(Map.of("grants", new String[]{"CHECKIN_WRITE"}));

        mvc.perform(put(grantPath).header("Authorization", "Bearer " + staffToken)
                .contentType("application/json").content(body))
            .andExpect(status().isForbidden());
        mvc.perform(put(grantPath).header("Authorization", "Bearer " + adminToken)
                .contentType("application/json").content(body))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.grants[0]").value("CHECKIN_WRITE"));
        mvc.perform(get(AUTH + "/me").header("Authorization", "Bearer " + staffToken))
            .andExpect(status().isUnauthorized());
        String newStaffToken = login("staff@example.test", ORIGINAL_PASSWORD);
        mvc.perform(get(AUTH + "/me").header("Authorization", "Bearer " + newStaffToken))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.permissions[0]").value("CHECKIN_WRITE"));
    }

    @Test
    void managerResetQueueExcludesUnassignedAndPrivilegedAccountsAndAuditsAccess() throws Exception {
        String managerEmail = "scope-manager@example.test";
        String mixedEmail = "mixed-reset@example.test";
        String unassignedEmail = "unassigned-reset@example.test";
        register(managerEmail).andExpect(status().isCreated());
        register(mixedEmail).andExpect(status().isCreated());
        register(unassignedEmail).andExpect(status().isCreated());
        register(EMAIL).andExpect(status().isCreated());
        replaceRole(managerEmail, "MANAGER");
        replaceRole(mixedEmail, "MEMBER", "ADMIN");
        replaceRole(unassignedEmail);
        String manager = "Bearer " + login(managerEmail, ORIGINAL_PASSWORD);

        for (String email : new String[]{EMAIL, mixedEmail, unassignedEmail}) {
            mvc.perform(post(AUTH + "/password-reset-requests").contentType("application/json")
                    .content(json.writeValueAsString(Map.of("email", email))))
                .andExpect(status().isAccepted());
        }

        String queuePath = "/api/v1/password-reset-requests";
        mvc.perform(get(queuePath).header("Authorization", manager))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.pagination.totalItems").value(1))
            .andExpect(jsonPath("$.data.length()").value(1))
            .andExpect(jsonPath("$.data[0].email").value(EMAIL));
        assertThat(database.sql("""
            SELECT COUNT(*) FROM audit_logs
            WHERE actor_user_id = :id AND action = 'PASSWORD_RESET_QUEUE_VIEWED'
            """).param("id", userId(managerEmail)).query(Long.class).single()).isEqualTo(1L);

        for (String email : new String[]{mixedEmail, unassignedEmail}) {
            long requestId = database.sql("SELECT id FROM password_reset_requests WHERE user_id = :userId")
                .param("userId", userId(email)).query(Long.class).single();
            mvc.perform(post(queuePath + "/" + requestId + "/grants").header("Authorization", manager))
                .andExpect(status().isNotFound());
        }
    }

    @Test
    void managerCanReadStaffGrantsOnlyForStaffTrainerScope() throws Exception {
        String managerEmail = "staff-scope-manager@example.test";
        String staffEmail = "ordinary-staff@example.test";
        register(managerEmail).andExpect(status().isCreated());
        register(staffEmail).andExpect(status().isCreated());
        replaceRole(managerEmail, "MANAGER");
        replaceRole(staffEmail, "STAFF");
        String manager = "Bearer " + login(managerEmail, ORIGINAL_PASSWORD);
        String grantPath = "/api/v1/users/" + userId(staffEmail) + "/staff-task-grants";

        mvc.perform(get(grantPath).header("Authorization", manager)).andExpect(status().isOk());
        replaceRole(staffEmail, "STAFF", "TRAINER");
        mvc.perform(get(grantPath).header("Authorization", manager)).andExpect(status().isOk());
        for (String outOfScopeRole : new String[]{"ADMIN", "MANAGER", "MEMBER"}) {
            replaceRole(staffEmail, "STAFF", outOfScopeRole);
            mvc.perform(get(grantPath).header("Authorization", manager)).andExpect(status().isNotFound());
        }
    }

    private long userId(String email) {
        return database.sql("SELECT id FROM users WHERE email = :email").param("email", email)
            .query(Long.class).single();
    }

    private void replaceRole(String email, String... roles) {
        long id = userId(email);
        database.sql("DELETE FROM user_roles WHERE user_id = :id").param("id", id).update();
        for (String role : roles) {
            database.sql("""
                INSERT INTO user_roles (user_id, role_id) SELECT :id, id FROM roles WHERE code = :role
                """).param("id", id).param("role", role).update();
        }
    }

    private org.springframework.test.web.servlet.ResultActions register(String email) throws Exception {
        return mvc.perform(post(AUTH + "/register").contentType("application/json")
            .content(json.writeValueAsString(Map.of("fullName", "Hội viên Demo", "email", email,
                "phone", "0900000000", "password", ORIGINAL_PASSWORD, "roles", new String[]{"ADMIN"}))));
    }

    private String login(String password) throws Exception {
        return login(EMAIL, password);
    }

    private String login(String email, String password) throws Exception {
        String response = mvc.perform(post(AUTH + "/login").contentType("application/json")
                .content(json.writeValueAsString(Map.of("email", email, "password", password))))
            .andExpect(status().isOk())
            .andReturn().getResponse().getContentAsString();
        return json.readTree(response).path("data").path("accessToken").asText();
    }

    private String credentials(String password) throws Exception {
        return json.writeValueAsString(Map.of("email", EMAIL, "password", password));
    }
}
