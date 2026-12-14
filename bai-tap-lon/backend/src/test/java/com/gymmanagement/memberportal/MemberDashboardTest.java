package com.gymmanagement.memberportal;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:fitzone-member-dashboard-tests;MODE=MySQL;DB_CLOSE_DELAY=-1",
    "spring.datasource.username=sa",
    "spring.datasource.password=",
    "spring.flyway.enabled=false",
    "spring.jpa.hibernate.ddl-auto=none"
}, classes = {com.gymmanagement.FitzoneApplication.class, MemberDashboardTest.OverviewClock.class})
@AutoConfigureMockMvc
@Sql({"/identity/schema.sql", "/members/schema.sql", "/food/schema.sql", "/memberportal/overview.sql"})
class MemberDashboardTest {

    private static final String ENDPOINT = "/api/v1/dashboard/member";

    @Autowired private MockMvc mvc;

    @DynamicPropertySource
    static void jwt(DynamicPropertyRegistry registry) {
        byte[] bytes = new byte[32];
        new SecureRandom().nextBytes(bytes);
        String key = Base64.getEncoder().encodeToString(bytes);
        registry.add("app.security.jwt-secret", () -> key);
    }

    @Test
    @WithMockUser(username = "41", roles = "MEMBER")
    void aggregatesOnlyPrincipalDataAndCountsVisitsAtLocalMonthBoundary() throws Exception {
        mvc.perform(get(ENDPOINT).param("memberId", "202"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.memberCode").value("OWNER"))
            .andExpect(jsonPath("$.data.memberships.length()").value(2))
            .andExpect(jsonPath("$.data.memberships[0].planName").value("Gói PT đã mua"))
            .andExpect(jsonPath("$.data.memberships[0].remainingPtSessions").value(4))
            .andExpect(jsonPath("$.data.memberships[0].reservedPtSessions").value(1))
            .andExpect(jsonPath("$.data.memberships[1].status").value("FROZEN"))
            .andExpect(jsonPath("$.data.upcomingBookings.length()").value(2))
            .andExpect(jsonPath("$.data.upcomingBookings[0].kind").value("PT"))
            .andExpect(jsonPath("$.data.upcomingBookings[1].classId").value("601"))
            .andExpect(jsonPath("$.data.recentFoodOrder.code").value("MON-201"))
            .andExpect(jsonPath("$.data.checkinsThisMonth").value(1))
            .andExpect(jsonPath("$.data.lastCheckinAt").value("2026-11-30T17:00:00Z"))
            .andExpect(jsonPath("$.data.unreadNotifications").value(1))
            .andExpect(jsonPath("$.data.outstandingVnd").value("262000"));
    }

    @Test
    @WithMockUser(username = "41", roles = "STAFF")
    void rejectsOperatorWithoutMemberRole() throws Exception {
        mvc.perform(get(ENDPOINT)).andExpect(status().isForbidden());
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class OverviewClock {
        @Bean
        @Primary
        Clock memberDashboardTestClock() {
            return Clock.fixed(Instant.parse("2026-12-03T03:00:00Z"), ZoneOffset.UTC);
        }
    }
}
