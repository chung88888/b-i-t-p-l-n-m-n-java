package com.gymmanagement.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:fitzone-staff-admin-tests;MODE=MySQL;DB_CLOSE_DELAY=-1",
    "spring.datasource.username=sa",
    "spring.datasource.password=",
    "spring.flyway.enabled=false",
    "spring.jpa.hibernate.ddl-auto=none"
})
@AutoConfigureMockMvc
@Sql({"/identity/schema.sql", "/identity/staff.sql"})
class StaffAdministrationTest {

    private static final String API = "/api/v1";
    private static final String TEST_PASSWORD = "Staff-Test-Demo-2026";

    @Autowired private MockMvc mvc;
    @Autowired private JdbcClient db;
    @Autowired private ObjectMapper json;

    @DynamicPropertySource
    static void testJwt(DynamicPropertyRegistry registry) {
        byte[] bytes = new byte[32];
        new SecureRandom().nextBytes(bytes);
        String secret = Base64.getEncoder().encodeToString(bytes);
        registry.add("app.security.jwt-secret", () -> secret);
    }

    @Test
    void managerCanCreateAndFindOnlyScopedAccounts() throws Exception {
        RequestPostProcessor manager = actor(42, "MANAGER");
        JsonNode created = request(post(API + "/users").with(manager),
            account("employee@example.test", "STAFF", "TRAINER"), 201);
        String id = created.path("id").asText();
        assertThat(created.path("roles").size()).isEqualTo(2);
        assertThat(db.sql("SELECT password_hash FROM users WHERE id=:id").param("id", Long.valueOf(id))
            .query(String.class).single()).startsWith("$2").doesNotContain(TEST_PASSWORD);
        mvc.perform(get(API + "/users").with(manager).param("q", "employee").param("role", "STAFF"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data[0].id").value(id));
        mvc.perform(get(API + "/users/41").with(manager)).andExpect(status().isNotFound());
        mvc.perform(get(API + "/users/43").with(manager)).andExpect(status().isNotFound());
        request(post(API + "/users").with(manager), account("elevated@example.test", "ADMIN"), 403);
        request(patch(API + "/users/" + id).with(manager), Map.of("roles", List.of("ADMIN")), 403);
        mvc.perform(get(API + "/users").with(actor(43, "MEMBER"))).andExpect(status().isForbidden());
    }

    @Test
    void revokesSessionsAndClearsGrantsWhenStaffRoleIsRemoved() throws Exception {
        RequestPostProcessor administrator = actor(41, "ADMIN");
        String email = "desk@example.test";
        String id = request(post(API + "/users").with(administrator), account(email, "STAFF"), 201)
            .path("id").asText();
        request(put(API + "/users/" + id + "/staff-task-grants").with(administrator),
            Map.of("grants", List.of("POS_WRITE")), 200);
        String original = login(email);
        request(patch(API + "/users/" + id).with(administrator), Map.of("roles", List.of("TRAINER")), 200);
        mvc.perform(get(API + "/auth/me").header("Authorization", "Bearer " + original))
            .andExpect(status().isUnauthorized());
        assertThat(db.sql("SELECT COUNT(*) FROM staff_task_grants WHERE user_id=:id")
            .param("id", Long.valueOf(id)).query(Long.class).single()).isZero();
        request(patch(API + "/users/" + id).with(administrator), Map.of("roles", List.of("STAFF")), 200);
        String restored = login(email);
        mvc.perform(get(API + "/auth/me").header("Authorization", "Bearer " + restored))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.permissions.length()").value(0));
        request(patch(API + "/users/" + id).with(administrator), Map.of("isActive", false), 200);
        mvc.perform(get(API + "/auth/me").header("Authorization", "Bearer " + restored))
            .andExpect(status().isUnauthorized());
        request(post(API + "/auth/login"), Map.of("email", email, "password", TEST_PASSWORD), 401);
    }

    @Test
    void preventsSelfLockoutAndPreservesMemberRole() throws Exception {
        RequestPostProcessor administrator = actor(41, "ADMIN");
        request(patch(API + "/users/41").with(administrator), Map.of("isActive", false), 409);
        request(patch(API + "/users/41").with(administrator), Map.of("roles", List.of("MANAGER")), 409);
        request(patch(API + "/users/43").with(administrator), Map.of("roles", List.of("STAFF")), 409);
        request(post(API + "/users").with(administrator), account("member-role@example.test", "MEMBER"), 422);
    }

    @Test
    void employeeChangesAreScopedAndArchivePreservesHistory() throws Exception {
        RequestPostProcessor manager = actor(42, "MANAGER");
        String userId = request(post(API + "/users").with(manager), account("profile@example.test", "STAFF"), 201)
            .path("id").asText();
        String id = request(post(API + "/employees").with(manager),
            Map.of("userId", userId, "code", "NV-01", "jobTitle", "Lễ tân", "hiredOn", "2020-06-01"), 201)
            .path("id").asText();
        mvc.perform(get(API + "/employees").with(manager).param("q", "NV-01").param("role", "STAFF"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data[0].userId").value(userId));
        request(patch(API + "/employees/" + id).with(manager),
            Map.of("jobTitle", "Phụ trách quầy", "phone", "0900000000"), 200);
        mvc.perform(delete(API + "/employees/" + id).with(manager)).andExpect(status().isNoContent());
        mvc.perform(get(API + "/employees/" + id).with(manager)).andExpect(status().isOk())
            .andExpect(jsonPath("$.data.status").value("ARCHIVED"))
            .andExpect(jsonPath("$.data.jobTitle").value("Phụ trách quầy"));
        assertThat(db.sql("SELECT COUNT(*) FROM audit_logs WHERE object_type='EMPLOYEE'")
            .query(Long.class).single()).isEqualTo(3);
    }

    private String login(String email) throws Exception {
        return request(post(API + "/auth/login"), Map.of("email", email, "password", TEST_PASSWORD), 200)
            .path("accessToken").asText();
    }

    private JsonNode request(MockHttpServletRequestBuilder req, Object body, int expected) throws Exception {
        String response = mvc.perform(req.contentType("application/json").content(json.writeValueAsString(body)))
            .andExpect(status().is(expected)).andReturn().getResponse().getContentAsString();
        return json.readTree(response).path("data");
    }

    private static Map<String, Object> account(String email, String... roles) {
        return Map.of("email", email, "fullName", "Tài khoản thử", "password", TEST_PASSWORD, "roles", List.of(roles));
    }

    private static RequestPostProcessor actor(long id, String role) {
        return jwt().jwt(token -> token.subject(Long.toString(id)))
            .authorities(new SimpleGrantedAuthority("ROLE_" + role));
    }
}
