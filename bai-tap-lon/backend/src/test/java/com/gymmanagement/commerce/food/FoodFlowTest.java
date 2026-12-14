package com.gymmanagement.commerce.food;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.List;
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
    "spring.datasource.url=jdbc:h2:mem:fitzone-food-tests;MODE=MySQL;DB_CLOSE_DELAY=-1",
    "spring.datasource.username=sa",
    "spring.datasource.password=",
    "spring.flyway.enabled=false",
    "spring.jpa.hibernate.ddl-auto=none"
})
@AutoConfigureMockMvc
@Sql({"/identity/schema.sql", "/members/schema.sql", "/food/schema.sql"})
class FoodFlowTest {

    private static final String API = "/api/v1";
    private static final String PASS = "Demo-Foods-Test-529";

    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper json;
    @Autowired private JdbcClient database;

    @DynamicPropertySource
    static void jwt(DynamicPropertyRegistry registry) {
        byte[] bytes = new byte[32];
        new SecureRandom().nextBytes(bytes);
        String encoded = Base64.getEncoder().encodeToString(bytes);
        registry.add("app.security.jwt-secret", () -> encoded);
    }

    @Test
    void catalogFiltersByCategoryCaloriesAndSearch() throws Exception {
        String operator = user("operator@food.test", "MANAGER");
        String member = user("member@food.test", "MEMBER");
        String food = addMenu(operator, 2);
        mvc.perform(get(API + "/food-items").header("Authorization", member)
                .param("q", "test chicken").param("minCalories", "120").param("maxCalories", "200"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.pagination.totalItems").value(1))
            .andExpect(jsonPath("$.data[0].id").value(food))
            .andExpect(jsonPath("$.data[0].proteinG").value(31));
        mvc.perform(get(API + "/food-items").header("Authorization", member).param("maxCalories", "100"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.length()").value(0));
    }

    @Test
    void foodOrderSnapshotsNutritionAndPaymentIsAtomicWithStockAndState() throws Exception {
        String operator = user("operator@food.test", "MANAGER");
        String member = user("member@food.test", "MEMBER");
        String unrelated = user("unrelated@food.test", "MEMBER");
        String food = addMenu(operator, 2);
        String future = Instant.now().plus(2, ChronoUnit.HOURS).toString();
        JsonNode pending = posted("/food-orders", member, Map.of("pickupAt", future,
            "items", List.of(Map.of("foodItemId", food, "quantity", 2))), 201);
        String orderId = pending.path("id").asText();
        String invoice = pending.path("invoice").path("id").asText();
        assertThat(pending.path("totalVnd").asText()).isEqualTo("120000");
        assertThat(pending.path("totalCalories").decimalValue()).isEqualByComparingTo("330");
        mvc.perform(patch(API + "/food-items/" + food).header("Authorization", operator)
                .contentType("application/json").content("{\"calories\":185,\"priceVnd\":\"72000\"}"))
            .andExpect(status().isOk());
        mvc.perform(get(API + "/food-orders/" + orderId).header("Authorization", member))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.items[0].calories").value(165))
            .andExpect(jsonPath("$.data.items[0].unitPriceVnd").value("60000"));
        mvc.perform(get(API + "/food-orders/" + orderId).header("Authorization", unrelated))
            .andExpect(status().isNotFound());

        posted("/food-inventory-transactions", operator,
            Map.of("foodItemId", food, "type", "ISSUE", "quantity", 1, "reason", "Hỏng"), 201);
        String paymentPath = API + "/invoices/" + invoice + "/payments";
        String body = json.writeValueAsString(Map.of("amountVnd", "120000", "method", "CASH"));
        mvc.perform(post(paymentPath).header("Authorization", operator).header("Idempotency-Key", "food-counter-paid-1")
                .contentType("application/json").content(body))
            .andExpect(status().isConflict()).andExpect(jsonPath("$.error.code").value("INSUFFICIENT_STOCK"));
        assertThat(database.sql("SELECT COUNT(*) FROM payments").query(Long.class).single()).isZero();
        assertThat(database.sql("SELECT status FROM food_orders").query(String.class).single()).isEqualTo("PENDING");

        posted("/food-inventory-transactions", operator,
            Map.of("foodItemId", food, "type", "RECEIPT", "quantity", 1, "reason", "Bổ sung"), 201);
        mvc.perform(post(paymentPath).header("Authorization", operator).header("Idempotency-Key", "food-counter-paid-1")
                .contentType("application/json").content(body))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.invoiceStatus").value("PAID"));
        mvc.perform(post(paymentPath).header("Authorization", operator).header("Idempotency-Key", "food-counter-paid-1")
                .contentType("application/json").content(body))
            .andExpect(status().isOk());
        assertThat(database.sql("SELECT COUNT(*) FROM payments").query(Long.class).single()).isEqualTo(1L);
        assertThat(database.sql("SELECT stock_quantity FROM food_items").query(Integer.class).single()).isZero();
        assertThat(database.sql("SELECT COUNT(*) FROM food_inventory_transactions WHERE type='SALE'")
            .query(Long.class).single()).isEqualTo(1L);
        assertThat(database.sql("SELECT status FROM food_orders").query(String.class).single()).isEqualTo("CONFIRMED");

        String transition = "/food-orders/" + orderId + "/status-transitions";
        posted(transition, operator, Map.of("toStatus", "READY"), 409);
        posted(transition, operator, Map.of("toStatus", "PREPARING"), 200);
        posted(transition, operator, Map.of("toStatus", "READY"), 200);
        posted(transition, operator, Map.of("toStatus", "COMPLETED"), 200);
        assertThat(database.sql("SELECT COUNT(*) FROM notifications").query(Long.class).single()).isEqualTo(2L);
    }

    @Test
    void memberCanCancelOnlyUnpaidOwnedOrderAndClosingHoursApply() throws Exception {
        String operator = user("operator@food.test", "MANAGER");
        String member = user("member@food.test", "MEMBER");
        String food = addMenu(operator, 3);
        Map<String, Object> order = Map.of("pickupAt", Instant.now().plus(2, ChronoUnit.HOURS).toString(),
            "items", List.of(Map.of("foodItemId", food, "quantity", 1)));
        JsonNode pending = posted("/food-orders", member, order, 201);
        JsonNode cancelled = posted("/food-orders/" + pending.path("id").asText() + "/cancellations",
            member, Map.of("reason", "Đổi lịch"), 200);
        assertThat(cancelled.path("status").asText()).isEqualTo("CANCELLED");
        assertThat(cancelled.path("invoice").path("status").asText()).isEqualTo("VOID");
        assertThat(database.sql("SELECT metadata FROM audit_logs WHERE outcome='CANCELLED'")
            .query(String.class).single()).contains("Đổi lịch");
        assertThat(database.sql("SELECT stock_quantity FROM food_items").query(Integer.class).single()).isEqualTo(3);
        posted("/food-orders", member, Map.of("pickupAt", Instant.MAX.toString(),
            "items", List.of(Map.of("foodItemId", food, "quantity", 1))), 422);
        database.sql("DELETE FROM club_opening_hours").update();
        posted("/food-orders", member, order, 422);
    }

    private String addMenu(String operator, int stock) throws Exception {
        String category = posted("/food-categories", operator,
            Map.of("code", "HEALTHY", "name", "Healthy", "isActive", true), 201).path("id").asText();
        var values = Map.ofEntries(Map.entry("code", "CHICKEN"), Map.entry("name", "Test chicken"),
            Map.entry("description", "Thơm"), Map.entry("categoryIds", List.of(category)), Map.entry("priceVnd", "60000"),
            Map.entry("calories", 165), Map.entry("proteinG", 31), Map.entry("carbohydrateG", 0), Map.entry("fatG", 3.6),
            Map.entry("tracksStock", true), Map.entry("isAvailable", true));
        String item = posted("/food-items", operator, values, 201).path("id").asText();
        posted("/food-inventory-transactions", operator,
            Map.of("foodItemId", item, "type", "RECEIPT", "quantity", stock, "reason", "Nhập món"), 201);
        return item;
    }

    private JsonNode posted(String path, String token, Object body, int code) throws Exception {
        var req = post(API + path).contentType("application/json").content(json.writeValueAsString(body));
        if (token != null) {
            req.header("Authorization", token);
        }
        String response = mvc.perform(req).andExpect(status().is(code)).andReturn().getResponse().getContentAsString();
        return json.readTree(response).path("data");
    }

    private String user(String email, String role) throws Exception {
        JsonNode registered = posted("/auth/register", null,
            Map.of("fullName", email, "email", email, "phone", "0900000000", "password", PASS), 201);
        if (!role.equals("MEMBER")) {
            database.sql("UPDATE user_roles SET role_id=(SELECT id FROM roles WHERE code=:role) WHERE user_id=:id")
                .param("role", role).param("id", registered.path("id").asLong()).update();
        }
        return "Bearer " + posted("/auth/login", null, Map.of("email", email, "password", PASS), 200)
            .path("accessToken").asText();
    }
}
