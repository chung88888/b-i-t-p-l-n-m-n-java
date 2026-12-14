package com.gymmanagement.booking;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.gymmanagement.common.SqlWrite;
import java.math.BigDecimal;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

@SpringBootTest
@AutoConfigureMockMvc
@EnabledIfEnvironmentVariable(named = "FITZONE_BOOKING_MYSQL_URL", matches = "jdbc:mysql:.*")
class BookingMySqlTest {
    private static final Instant BEFORE = Instant.parse("2040-01-02T00:00:00Z");
    private static final String API = "/api/v1";

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcClient db;
    @Autowired TestClock clock;
    private String code;
    private long admin;
    private long trainerUser;
    private long otherTrainerUser;
    private long memberUser;
    private long otherMemberUser;
    private long noPassUser;
    private long trainer;
    private long otherTrainer;
    private long room;
    private long otherRoom;
    private long member;
    private long otherMember;
    private long plan;

    @DynamicPropertySource
    static void config(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> System.getenv("FITZONE_BOOKING_MYSQL_URL"));
        registry.add("spring.datasource.username", () -> System.getenv("DB_USER"));
        registry.add("spring.datasource.password", () -> System.getenv("DB_PASSWORD"));
        byte[] key = new byte[32];
        new SecureRandom().nextBytes(key);
        registry.add("app.security.jwt-secret", () -> Base64.getEncoder().encodeToString(key));
    }

    @BeforeEach
    void createFixture() throws Exception {
        clock.set(BEFORE);
        code = "BKG-" + UUID.randomUUID().toString().substring(0, 8);
        admin = account("admin");
        trainerUser = account("trainer");
        otherTrainerUser = account("trainer2");
        memberUser = account("member");
        otherMemberUser = account("member2");
        noPassUser = account("member3");
        db.sql("""
            INSERT INTO club_opening_hours (weekday, opens_minute, closes_minute, updated_by_user_id)
            SELECT weekday,360,1320,:admin FROM (
                SELECT 1 AS weekday UNION ALL SELECT 2 UNION ALL SELECT 3 UNION ALL SELECT 4
                UNION ALL SELECT 5 UNION ALL SELECT 6 UNION ALL SELECT 7
            ) AS days
            ON DUPLICATE KEY UPDATE club_opening_hours.weekday = days.weekday
            """).param("admin", admin).update();
        member = member(memberUser, "-M1");
        otherMember = member(otherMemberUser, "-M2");
        member(noPassUser, "-M3");
        plan = SqlWrite.insert(db.sql("""
            INSERT INTO membership_plans (code,name,duration_value,duration_unit,list_price,pt_session_limit)
            VALUES (:code,'Test Club',2,'MONTH',600000,1)
            """).param("code", code));
        membership(member);
        membership(otherMember);
        trainer = createTrainer(trainerUser, "-T1");
        otherTrainer = createTrainer(otherTrainerUser, "-T2");
        room = createRoom("-R1");
        otherRoom = createRoom("-R2");
        for (long who : List.of(trainer, otherTrainer)) {
            write("/trainers/" + who + "/work-schedules", admin, "ADMIN",
                Map.of("startAt", at("02:00"), "endAt", at("08:00")))
                .andExpect(status().isCreated());
        }
    }

    @AfterEach
    void deleteFixture() {
        var users = List.of(admin, trainerUser, otherTrainerUser, memberUser, otherMemberUser, noPassUser);
        db.sql("DELETE FROM audit_logs WHERE actor_user_id IN (:users)").param("users", users).update();
        db.sql("DELETE FROM club_opening_hours WHERE updated_by_user_id = :admin").param("admin", admin).update();
        db.sql("DELETE FROM class_bookings WHERE member_id IN (:members)").param("members", List.of(member, otherMember)).update();
        db.sql("DELETE FROM pt_sessions WHERE member_id IN (:members)").param("members", List.of(member, otherMember)).update();
        var trainers = List.of(trainer, otherTrainer);
        db.sql("DELETE FROM classes WHERE trainer_id IN (:trainers)").param("trainers", trainers).update();
        db.sql("DELETE FROM trainer_schedules WHERE trainer_id IN (:trainers)").param("trainers", trainers).update();
        db.sql("DELETE FROM trainer_compensation_settings WHERE trainer_id IN (:trainers)").param("trainers", trainers).update();
        db.sql("DELETE FROM trainers WHERE id IN (:trainers)").param("trainers", trainers).update();
        db.sql("DELETE FROM rooms WHERE id IN (:rooms)").param("rooms", List.of(room, otherRoom)).update();
        db.sql("DELETE FROM member_memberships WHERE plan_id = :plan").param("plan", plan).update();
        db.sql("DELETE FROM membership_plans WHERE id = :plan").param("plan", plan).update();
        db.sql("DELETE FROM members WHERE user_id IN (:users)").param("users", users).update();
        db.sql("DELETE FROM user_roles WHERE user_id IN (:users)").param("users", users).update();
        db.sql("DELETE FROM users WHERE id IN (:users)").param("users", users).update();
    }

    @Test
    void availabilityAdvertisesOnlyTrainerHoursInsideClubOpeningHours() throws Exception {
        write("/trainers/" + trainer + "/work-schedules", admin, "ADMIN",
            Map.of("startAt", at("14:00"), "endAt", at("16:00")))
            .andExpect(status().isCreated());

        String endpoint = API + "/trainers/" + trainer + "/availability";
        mvc.perform(get(endpoint).with(caller(memberUser, "MEMBER"))
                .param("from", at("13:00").toString()).param("to", at("16:00").toString())
                .param("durationMinutes", "30"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.length()").value(1))
            .andExpect(jsonPath("$.data[0].startAt").value(at("14:00").toString()))
            .andExpect(jsonPath("$.data[0].endAt").value(at("15:00").toString()));
        mvc.perform(get(endpoint).with(caller(memberUser, "MEMBER"))
                .param("from", at("13:00").toString()).param("to", at("16:00").toString())
                .param("durationMinutes", "90"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.length()").value(0));
    }

    @Test
    void concurrentClassReservationsAllowExactlyOneLastSeatAndOnlyAssignedTrainerCanAttend() throws Exception {
        long group = createClass(trainer, room, "03:00", "04:00");
        String endpoint = "/classes/" + group + "/bookings";
        var ready = new CountDownLatch(1);
        var executor = Executors.newFixedThreadPool(2);
        try {
            var first = executor.submit(() -> {
                ready.await();
                return write(endpoint, memberUser, "MEMBER", Map.of()).andReturn();
            });
            var second = executor.submit(() -> {
                ready.await();
                return write(endpoint, otherMemberUser, "MEMBER", Map.of()).andReturn();
            });
            ready.countDown();
            MvcResult a = first.get(10, TimeUnit.SECONDS);
            MvcResult b = second.get(10, TimeUnit.SECONDS);
            assertThat(List.of(a.getResponse().getStatus(), b.getResponse().getStatus())).containsExactlyInAnyOrder(201, 409);
            MvcResult success = a.getResponse().getStatus() == 201 ? a : b;
            MvcResult rejected = success == a ? b : a;
            assertThat(json.readTree(rejected.getResponse().getContentAsString()).at("/error/code").asText())
                .isEqualTo("CAPACITY_EXCEEDED");
            long id = responseId(success);
            String attend = "/class-bookings/" + id + "/attendance";
            clock.set(at("03:10"));
            write(attend, otherTrainerUser, "TRAINER", Map.of("status", "ATTENDED")).andExpect(status().isNotFound());
            write(attend, trainerUser, "TRAINER", Map.of("status", "ATTENDED"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.status").value("ATTENDED"));
            assertThat(db.sql("SELECT COUNT(*) FROM class_bookings WHERE class_id = :class AND status = 'ATTENDED'")
                .param("class", group).query(Long.class).single()).isEqualTo(1L);
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void crossChecksTrainerRoomAndMemberOverlapsAndAcceptsAdjacentIntervals() throws Exception {
        long group = createClass(trainer, room, "03:00", "04:00");
        write("/classes", admin, "ADMIN", classBody(trainer, otherRoom, "03:30", "04:30"))
            .andExpect(status().isConflict()).andExpect(jsonPath("$.error.code").value("SLOT_CONFLICT"));
        write("/classes", admin, "ADMIN", classBody(otherTrainer, room, "03:30", "04:30"))
            .andExpect(status().isConflict()).andExpect(jsonPath("$.error.code").value("SLOT_CONFLICT"));
        createClass(trainer, room, "04:00", "05:00");
        write("/classes/" + group + "/bookings", memberUser, "MEMBER", Map.of()).andExpect(status().isCreated());
        write("/pt-sessions", memberUser, "MEMBER", ptBody(otherTrainer, otherRoom, "03:00", "04:00"))
            .andExpect(status().isConflict()).andExpect(jsonPath("$.error.code").value("SLOT_CONFLICT"));
        mvc.perform(get(API + "/members/" + member + "/bookings").with(caller(otherMemberUser, "MEMBER")))
            .andExpect(status().isNotFound());
        mvc.perform(get(API + "/members/" + member + "/bookings").with(caller(memberUser, "MEMBER")))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data[0].classId").value(Long.toString(group)));
    }

    @Test
    void cancelledPtReleasesTheLastCreditAndCompletionOnlyRecordsOneCommission() throws Exception {
        write("/pt-sessions", noPassUser, "MEMBER", ptBody(trainer, room, "03:00", "04:00"))
            .andExpect(status().isConflict()).andExpect(jsonPath("$.error.code").value("ENTITLEMENT_REQUIRED"));
        long first = responseId(write("/pt-sessions", memberUser, "MEMBER", ptBody(trainer, room, "03:00", "04:00"))
            .andExpect(status().isCreated()).andReturn());
        assertThat(responseId(write("/pt-sessions", memberUser, "MEMBER", ptBody(trainer, room, "03:00", "04:00"))
            .andExpect(status().isCreated()).andReturn())).isEqualTo(first);
        write("/pt-sessions", memberUser, "MEMBER", ptBody(trainer, room, "04:00", "05:00"))
            .andExpect(status().isConflict()).andExpect(jsonPath("$.error.code").value("PT_SESSIONS_EXHAUSTED"));
        write("/pt-sessions/" + first + "/cancellations", memberUser, "MEMBER", Map.of("reason", "Đổi giờ"))
            .andExpect(status().isOk());
        long next = responseId(write("/pt-sessions", memberUser, "MEMBER", ptBody(trainer, room, "04:00", "05:00"))
            .andExpect(status().isCreated()).andReturn());
        clock.set(at("04:10"));
        String finish = "/pt-sessions/" + next + "/attendance";
        write(finish, memberUser, "MEMBER", Map.of("status", "COMPLETED")).andExpect(status().isForbidden());
        for (int attempt = 0; attempt < 2; ++attempt) {
            write(finish, trainerUser, "TRAINER", Map.of("status", "COMPLETED"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.status").value("COMPLETED"));
        }
        assertThat(db.sql("SELECT commission_amount FROM pt_sessions WHERE id = :id")
            .param("id", next).query(BigDecimal.class).single()).isEqualByComparingTo("120000");
        assertThat(db.sql("""
            SELECT COUNT(*) FROM audit_logs WHERE object_type = 'PT_SESSION' AND object_id = :id
                AND action = 'PT_SESSION_ATTENDANCE'
            """).param("id", next).query(Long.class).single()).isEqualTo(1L);
    }

    private long account(String suffix) {
        long user = SqlWrite.insert(db.sql("""
            INSERT INTO users (email,password_hash,display_name) VALUES (:email,'unused-test-fixture','Booking test')
            """).param("email", code + "-" + suffix + "@example.test"));
        if (suffix.startsWith("trainer")) {
            db.sql("INSERT INTO user_roles (user_id,role_id) SELECT :id,id FROM roles WHERE code = 'TRAINER'")
                .param("id", user).update();
        }
        return user;
    }

    private long member(long user, String suffix) {
        return SqlWrite.insert(db.sql("""
            INSERT INTO members (user_id,code,full_name,joined_on) VALUES (:user,:code,'Hội viên test',:joined)
            """).param("user", user).param("code", code + suffix).param("joined", LocalDate.of(2039, 12, 20)));
    }

    private void membership(long memberId) {
        db.sql("""
            INSERT INTO member_memberships (member_id,plan_id,starts_on,ends_on_exclusive,status,session_limit,plan_snapshot)
            VALUES (:member,:plan,'2039-12-20','2040-02-20','ACTIVE',1,
                JSON_OBJECT('code',:code,'name','Test Club','priceVnd','600000','durationValue',2,'durationUnit','MONTH',
                    'serviceCodes',JSON_ARRAY('YOGA','PT'),'accessWindows',JSON_ARRAY(),'ptSessions',1))
            """).param("member", memberId).param("plan", plan).param("code", code).update();
    }

    private long createTrainer(long user, String suffix) throws Exception {
        return responseId(write("/trainers", admin, "ADMIN", Map.of("code", code + suffix, "fullName", "Huấn luyện viên test",
            "specialties", List.of("Yoga"), "yearsExperience", 3, "salaryVnd", "9000000",
            "commissionRate", 20, "userId", Long.toString(user))).andExpect(status().isCreated()).andReturn());
    }

    private long createRoom(String suffix) throws Exception {
        return responseId(write("/rooms", admin, "ADMIN", Map.of("code", code + suffix, "name", "Phòng test", "capacity", 12))
            .andExpect(status().isCreated()).andReturn());
    }

    private long createClass(long trainer, long room, String start, String end) throws Exception {
        return responseId(write("/classes", admin, "ADMIN", classBody(trainer, room, start, end))
            .andExpect(status().isCreated()).andReturn());
    }

    private Map<String, Object> classBody(long trainer, long room, String start, String end) {
        return Map.of("title", code, "type", "YOGA", "trainerId", Long.toString(trainer), "roomId", Long.toString(room),
            "startAt", at(start), "endAt", at(end), "capacity", 1);
    }

    private Map<String, Object> ptBody(long trainer, long room, String start, String end) {
        return Map.of("trainerId", Long.toString(trainer), "roomId", Long.toString(room),
            "startAt", at(start), "endAt", at(end));
    }

    private ResultActions write(String endpoint, long user, String role, Map<String, ?> body) throws Exception {
        return mvc.perform(post(API + endpoint).with(caller(user, role)).contentType("application/json")
            .content(json.writeValueAsString(body)));
    }

    private static RequestPostProcessor caller(long user, String role) {
        return jwt().jwt(token -> token.subject(Long.toString(user))).authorities(new SimpleGrantedAuthority("ROLE_" + role));
    }

    private long responseId(MvcResult result) throws Exception {
        return Long.parseLong(json.readTree(result.getResponse().getContentAsByteArray()).at("/data/id").asText());
    }

    private static Instant at(String time) {
        return Instant.parse("2040-01-02T" + time + ":00Z");
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class ClockConfiguration {
        @Bean
        @Primary
        TestClock bookingTestClock() {
            return new TestClock();
        }
    }

    static class TestClock extends Clock {
        private final AtomicReference<Instant> current = new AtomicReference<>(BEFORE);

        void set(Instant instant) {
            current.set(instant);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return Clock.fixed(instant(), zone);
        }

        @Override
        public Instant instant() {
            return current.get();
        }
    }
}
