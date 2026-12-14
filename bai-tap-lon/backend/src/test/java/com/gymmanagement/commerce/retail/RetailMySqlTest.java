package com.gymmanagement.commerce.retail;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.gymmanagement.common.SqlWrite;
import java.security.SecureRandom;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;

@SpringBootTest
@AutoConfigureMockMvc
@EnabledIfEnvironmentVariable(named = "FITZONE_RETAIL_MYSQL_URL", matches = "jdbc:mysql:.*")
class RetailMySqlTest {
    private static final String API = "/api/v1";
    private static final ZoneId CLUB_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcClient db;
    private long admin;
    private long category;
    private long supplier;
    private String product;
    private String tag;

    @DynamicPropertySource
    static void config(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> System.getenv("FITZONE_RETAIL_MYSQL_URL"));
        registry.add("spring.datasource.username", () -> System.getenv("DB_USER"));
        registry.add("spring.datasource.password", () -> System.getenv("DB_PASSWORD"));
        byte[] key = new byte[32];
        new SecureRandom().nextBytes(key);
        registry.add("app.security.jwt-secret", () -> Base64.getEncoder().encodeToString(key));
    }

    @BeforeEach
    void createCatalog() throws Exception {
        tag = "RET-" + UUID.randomUUID().toString().substring(0, 8);
        admin = SqlWrite.insert(db.sql("""
            INSERT INTO users (email,password_hash,display_name) VALUES (:email,'unused-test-fixture','Retail test')
            """).param("email", tag + "@example.test"));
        category = response(write("/categories", Map.of("code", tag + "-C", "name", "Kho thử"))
            .andExpect(status().isCreated()).andReturn()).path("id").asLong();
        supplier = response(write("/suppliers", Map.of("code", tag + "-S", "name", "Nhà cung cấp thử"))
            .andExpect(status().isCreated()).andReturn()).path("id").asLong();
        product = makeProduct("-P", "Nước khoáng thử", "12000");
    }

    @AfterEach
    void deleteFixture() {
        db.sql("DELETE FROM audit_logs WHERE actor_user_id = :admin").param("admin", admin).update();
        db.sql("DELETE FROM inventory_transactions WHERE recorded_by_user_id = :admin").param("admin", admin).update();
        db.sql("""
            DELETE FROM payments WHERE invoice_id IN (
                SELECT i.id FROM invoices i JOIN orders o ON o.id = i.order_id WHERE o.created_by_user_id = :admin
            )
            """).param("admin", admin).update();
        db.sql("""
            DELETE FROM debts WHERE invoice_id IN (
                SELECT i.id FROM invoices i JOIN orders o ON o.id = i.order_id WHERE o.created_by_user_id = :admin
            )
            """).param("admin", admin).update();
        db.sql("""
            DELETE FROM invoices WHERE order_id IN (SELECT id FROM orders WHERE created_by_user_id = :admin)
            """).param("admin", admin).update();
        db.sql("""
            DELETE FROM order_details WHERE order_id IN (SELECT id FROM orders WHERE created_by_user_id = :admin)
            """).param("admin", admin).update();
        db.sql("DELETE FROM orders WHERE created_by_user_id = :admin").param("admin", admin).update();
        db.sql("""
            DELETE FROM inventory_lots WHERE product_id IN (SELECT id FROM products WHERE category_id = :category)
            """).param("category", category).update();
        db.sql("DELETE FROM products WHERE category_id = :category").param("category", category).update();
        db.sql("DELETE FROM categories WHERE id = :category").param("category", category).update();
        db.sql("DELETE FROM suppliers WHERE id = :supplier").param("supplier", supplier).update();
        db.sql("DELETE FROM users WHERE id = :admin").param("admin", admin).update();
    }

    @Test
    void appliesFefoAndUsesOriginalPriceWhenPaymentIsReplayed() throws Exception {
        LocalDate today = LocalDate.now(CLUB_ZONE);
        receipt(product, "LATER", 4, today.plusDays(10));
        receipt(product, "FIRST", 2, today.plusDays(2));
        var issue = write("/inventory-transactions", Map.of("productId", product, "type", "ISSUE", "quantity", 3))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.data[0].lotCode").value("FIRST"))
            .andExpect(jsonPath("$.data[0].quantityDelta").value(-2))
            .andExpect(jsonPath("$.data[1].lotCode").value("LATER"))
            .andExpect(jsonPath("$.data[1].quantityDelta").value(-1));
        assertThat(response(issue.andReturn()).size()).isEqualTo(2);
        assertThat(stock(product)).isEqualTo(3);
        mvc.perform(get(API + "/products").param("categoryId", Long.toString(category)).param("lowStock", "true")
            .with(jwt().jwt(jwt -> jwt.subject(Long.toString(admin))).authorities(new SimpleGrantedAuthority("ROLE_STAFF"))))
            .andExpect(status().isOk());
        mvc.perform(get(API + "/inventory-transactions")
            .with(jwt().jwt(jwt -> jwt.subject(Long.toString(admin))).authorities(new SimpleGrantedAuthority("ROLE_STAFF"))))
            .andExpect(status().isForbidden());
        mvc.perform(delete(API + "/categories/" + category).with(operator()))
            .andExpect(status().isConflict()).andExpect(jsonPath("$.error.code").value("DEPENDENT_RECORDS"));

        JsonNode order = order(line(product, 2));
        String id = order.path("id").asText();
        String invoice = order.at("/invoice/id").asText();
        mvc.perform(patch(API + "/products/" + product).with(operator()).contentType("application/json")
            .content(json.writeValueAsString(Map.of("name", "Tên mới", "priceVnd", "18000"))))
            .andExpect(status().isOk());
        assertThat(stock(product)).isEqualTo(3);
        String key = UUID.randomUUID().toString();
        String payment = response(pay(invoice, "24000", key).andExpect(status().isOk()).andReturn()).path("id").asText();
        pay(invoice, "24000", key).andExpect(status().isOk()).andExpect(jsonPath("$.data.id").value(payment));
        mvc.perform(get(API + "/pos-orders/" + id).with(operator()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.status").value("COMPLETED"))
            .andExpect(jsonPath("$.data.items[0].productName").value("Nước khoáng thử"))
            .andExpect(jsonPath("$.data.items[0].unitPriceVnd").value("12000"));
        mvc.perform(get(API + "/pos-orders").param("status", "COMPLETED").with(operator()))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data[0].invoice.id").value(invoice));
        assertThat(stock(product)).isEqualTo(1);
        assertThat(paymentCount(invoice)).isEqualTo(1);
    }

    @Test
    void insufficientStockOnSecondLineRollsBackFirstLineAndAllowsUnpaidCancellation() throws Exception {
        String second = makeProduct("-P2", "Khăn tập thử", "20000");
        LocalDate today = LocalDate.now(CLUB_ZONE);
        receipt(product, "FIRST", 2, today.plusDays(10));
        receipt(second, "SECOND", 2, today.plusDays(10));
        write("/pos-orders", Map.of("items", List.of(line(product, 1), line(product, 1))))
            .andExpect(status().isUnprocessableEntity());
        JsonNode order = order(line(product, 1), line(second, 1));
        String id = order.path("id").asText();
        String invoice = order.at("/invoice/id").asText();
        write("/inventory-transactions", Map.of("productId", second, "type", "ISSUE", "quantity", 2))
            .andExpect(status().isCreated());

        pay(invoice, "32000", UUID.randomUUID().toString()).andExpect(status().isConflict())
            .andExpect(jsonPath("$.error.code").value("INSUFFICIENT_STOCK"));
        assertThat(stock(product)).isEqualTo(2);
        assertThat(paymentCount(invoice)).isZero();
        mvc.perform(get(API + "/pos-orders/" + id).with(operator()))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.status").value("PENDING"))
            .andExpect(jsonPath("$.data.invoice.status").value("OPEN"));
        write("/pos-orders/" + id + "/cancellations", Map.of("reason", "Không đủ hàng"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.status").value("CANCELLED"))
            .andExpect(jsonPath("$.data.invoice.status").value("VOID"));
        mvc.perform(delete(API + "/products/" + product).with(operator())).andExpect(status().isNoContent());
        mvc.perform(get(API + "/products/" + product).with(operator()))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.isActive").value(false));
    }

    @Test
    void concurrentInvoicesCannotConsumeTheSameLastItems() throws Exception {
        receipt(product, "SCARCE", 4, LocalDate.now(CLUB_ZONE).plusDays(2));
        JsonNode first = order(line(product, 3));
        JsonNode second = order(line(product, 3));
        String firstInvoice = first.at("/invoice/id").asText();
        String secondInvoice = second.at("/invoice/id").asText();
        var start = new CountDownLatch(1);
        var executor = Executors.newFixedThreadPool(2);
        try {
            var a = executor.submit(() -> {
                start.await();
                return pay(firstInvoice, "36000", UUID.randomUUID().toString()).andReturn();
            });
            var b = executor.submit(() -> {
                start.await();
                return pay(secondInvoice, "36000", UUID.randomUUID().toString()).andReturn();
            });
            start.countDown();
            var firstResult = a.get(10, TimeUnit.SECONDS);
            var secondResult = b.get(10, TimeUnit.SECONDS);
            assertThat(List.of(firstResult.getResponse().getStatus(), secondResult.getResponse().getStatus()))
                .containsExactlyInAnyOrder(200, 409);
            assertThat(paymentCount(firstInvoice) + paymentCount(secondInvoice)).isEqualTo(1);
            assertThat(stock(product)).isEqualTo(1);
        } finally {
            executor.shutdownNow();
        }
    }

    private String makeProduct(String suffix, String name, String price) throws Exception {
        return response(write("/products", Map.of("code", tag + suffix, "name", name, "categoryId", category,
            "supplierId", supplier, "costVnd", "6000", "priceVnd", price, "lowStockThreshold", 2))
            .andExpect(status().isCreated()).andReturn()).path("id").asText();
    }

    private void receipt(String productId, String lot, int quantity, LocalDate expires) throws Exception {
        write("/inventory-transactions", Map.of("productId", productId, "type", "RECEIPT", "quantity", quantity,
            "lotCode", lot, "unitCostVnd", "6000", "expiresOn", expires))
            .andExpect(status().isCreated()).andExpect(jsonPath("$.data[0].quantityDelta").value(quantity));
    }

    @SafeVarargs
    private final JsonNode order(Map<String, Object>... lines) throws Exception {
        return response(write("/pos-orders", Map.of("items", List.of(lines))).andExpect(status().isCreated()).andReturn());
    }

    private long stock(String productId) {
        return db.sql("SELECT SUM(quantity_available) FROM inventory_lots WHERE product_id = :id")
            .param("id", productId).query(Long.class).single();
    }

    private long paymentCount(String invoiceId) {
        return db.sql("SELECT COUNT(*) FROM payments WHERE invoice_id = :id")
            .param("id", invoiceId).query(Long.class).single();
    }

    private static Map<String, Object> line(String product, int quantity) {
        return Map.of("productId", product, "quantity", quantity);
    }

    private ResultActions pay(String invoice, String amount, String key) throws Exception {
        return mvc.perform(post(API + "/invoices/" + invoice + "/payments").with(operator())
            .header("Idempotency-Key", key).contentType("application/json")
            .content(json.writeValueAsString(Map.of("amountVnd", amount, "method", "CASH"))));
    }

    private ResultActions write(String endpoint, Map<String, ?> input) throws Exception {
        return mvc.perform(post(API + endpoint).with(operator()).contentType("application/json")
            .content(json.writeValueAsString(input)));
    }

    private org.springframework.test.web.servlet.request.RequestPostProcessor operator() {
        return jwt().jwt(jwt -> jwt.subject(Long.toString(admin))).authorities(new SimpleGrantedAuthority("ROLE_ADMIN"));
    }

    private JsonNode response(MvcResult result) throws Exception {
        return json.readTree(result.getResponse().getContentAsByteArray()).path("data");
    }
}
