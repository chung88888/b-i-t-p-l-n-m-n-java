package com.gymmanagement.commerce.retail;

import static com.gymmanagement.commerce.retail.RetailRules.conflict;
import static com.gymmanagement.commerce.retail.RetailRules.money;
import static com.gymmanagement.commerce.retail.RetailRules.nullable;
import static com.gymmanagement.common.SqlWrite.insert;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.gymmanagement.commerce.retail.RetailDtos.Category;
import com.gymmanagement.commerce.retail.RetailDtos.CategoryWrite;
import com.gymmanagement.commerce.retail.RetailDtos.Product;
import com.gymmanagement.commerce.retail.RetailDtos.ProductWrite;
import com.gymmanagement.commerce.retail.RetailDtos.Supplier;
import com.gymmanagement.commerce.retail.RetailDtos.SupplierWrite;
import com.gymmanagement.common.PageResponse;
import jakarta.validation.Validator;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Clock;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
class RetailCatalogService {
    private static final String PRODUCT_SELECT = """
        SELECT p.*, category.name AS category_name, supplier.name AS supplier_name,
            COALESCE(stock.available, 0) AS stock_quantity, stock.nearest_expiry
        """;
    private static final String PRODUCT_FROM = """
        FROM products p
        JOIN categories category ON category.id = p.category_id
        LEFT JOIN suppliers supplier ON supplier.id = p.default_supplier_id
        LEFT JOIN (
            SELECT product_id, SUM(quantity_available) AS available, MIN(expires_on) AS nearest_expiry
            FROM inventory_lots WHERE quantity_available > 0 AND (expires_on IS NULL OR expires_on >= :today)
            GROUP BY product_id
        ) stock ON stock.product_id = p.id
        """;

    private final RetailStore store;
    private final ObjectMapper json;
    private final Validator validator;
    private final Clock clock;

    RetailCatalogService(RetailStore store, ObjectMapper json, Validator validator, Clock clock) {
        this.store = store;
        this.json = json;
        this.validator = validator;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public PageResponse<Category> categories(String q, Boolean active, int page, int pageSize) {
        var args = new HashMap<String, Object>();
        String where = catalogFilter(q, active, args);
        return store.page("SELECT *", "FROM categories" + where, "name, id", args, (row, n) -> category(row), page,
            pageSize);
    }

    @Transactional(readOnly = true)
    public Category category(long id) {
        return store.sql("SELECT * FROM categories WHERE id = :id").param("id", id)
            .query((row, n) -> category(row)).optional().orElseThrow(RetailRules::missing);
    }

    @Transactional
    public Category createCategory(long actor, CategoryWrite input) {
        try {
            long id = insert(store.sql("""
                INSERT INTO categories (code,name,is_active) VALUES (:code,:name,:active)
                """).params(catalogArgs(input.code(), input.name(), input.isActive())));
            store.audit(actor, "CATEGORY_CREATED", "CATEGORY", id, null);
            return category(id);
        } catch (DuplicateKeyException error) {
            throw duplicate("danh mục");
        }
    }

    @Transactional
    public Category updateCategory(long actor, long id, ObjectNode updates) {
        lock("categories", id);
        Category current = category(id);
        requirePresentIfSet(updates, "isActive");
        CategoryWrite input = RetailRules.patch(new CategoryWrite(current.code(), current.name(), current.isActive()),
            updates, CategoryWrite.class, json, validator);
        var args = catalogArgs(input.code(), input.name(), input.isActive());
        args.put("id", id);
        try {
            store.sql("UPDATE categories SET code = :code, name = :name, is_active = :active WHERE id = :id")
                .params(args).update();
        } catch (DuplicateKeyException error) {
            throw duplicate("danh mục");
        }
        store.audit(actor, "CATEGORY_UPDATED", "CATEGORY", id, null);
        return category(id);
    }

    @Transactional
    public void deleteCategory(long actor, long id) {
        deleteReference(actor, id, "categories", "CATEGORY");
    }

    @Transactional(readOnly = true)
    public PageResponse<Supplier> suppliers(String q, Boolean active, int page, int pageSize) {
        var args = new HashMap<String, Object>();
        String where = catalogFilter(q, active, args);
        return store.page("SELECT *", "FROM suppliers" + where, "name, id", args, (row, n) -> supplier(row), page,
            pageSize);
    }

    @Transactional(readOnly = true)
    public Supplier supplier(long id) {
        return store.sql("SELECT * FROM suppliers WHERE id = :id").param("id", id)
            .query((row, n) -> supplier(row)).optional().orElseThrow(RetailRules::missing);
    }

    @Transactional
    public Supplier createSupplier(long actor, SupplierWrite input) {
        try {
            long id = insert(store.sql("""
                INSERT INTO suppliers (code,name,phone,email,address,is_active)
                VALUES (:code,:name,:phone,:email,:address,:active)
                """).params(supplierArgs(input)));
            store.audit(actor, "SUPPLIER_CREATED", "SUPPLIER", id, null);
            return supplier(id);
        } catch (DuplicateKeyException error) {
            throw duplicate("nhà cung cấp");
        }
    }

    @Transactional
    public Supplier updateSupplier(long actor, long id, ObjectNode updates) {
        lock("suppliers", id);
        Supplier current = supplier(id);
        requirePresentIfSet(updates, "isActive");
        SupplierWrite input = RetailRules.patch(new SupplierWrite(current.code(), current.name(), current.phone(),
            current.email(), current.address(), current.isActive()), updates, SupplierWrite.class, json, validator);
        var args = supplierArgs(input);
        args.put("id", id);
        try {
            store.sql("""
                UPDATE suppliers SET code = :code, name = :name, phone = :phone, email = :email, address = :address,
                    is_active = :active WHERE id = :id
                """).params(args).update();
        } catch (DuplicateKeyException error) {
            throw duplicate("nhà cung cấp");
        }
        store.audit(actor, "SUPPLIER_UPDATED", "SUPPLIER", id, null);
        return supplier(id);
    }

    @Transactional
    public void deleteSupplier(long actor, long id) {
        deleteReference(actor, id, "suppliers", "SUPPLIER");
    }

    @Transactional(readOnly = true)
    public PageResponse<Product> products(String q, Long category, Boolean active, Boolean lowStock, int page,
                                           int pageSize) {
        var args = new HashMap<String, Object>();
        args.put("today", today());
        var where = new StringBuilder(" WHERE 1 = 1");
        if (q != null && !q.isBlank()) {
            args.put("q", q.strip());
            where.append(" AND (LOCATE(:q,p.name)>0 OR LOCATE(:q,p.code)>0)");
        }
        if (category != null) {
            args.put("category", category);
            where.append(" AND p.category_id = :category");
        }
        if (active != null) {
            where.append(active ? " AND p.status = 'ACTIVE'" : " AND p.status <> 'ACTIVE'");
        }
        if (lowStock != null) {
            where.append(lowStock ? " AND COALESCE(stock.available,0) <= p.reorder_level"
                : " AND COALESCE(stock.available,0) > p.reorder_level");
        }
        return store.page(PRODUCT_SELECT, PRODUCT_FROM + where, "p.name, p.id", args, (row, n) -> product(row), page,
            pageSize);
    }

    @Transactional(readOnly = true)
    public Product product(long id) {
        return store.sql(PRODUCT_SELECT + PRODUCT_FROM + " WHERE p.id = :id").param("id", id).param("today", today())
            .query((row, n) -> product(row)).optional().orElseThrow(RetailRules::missing);
    }

    @Transactional
    public Product createProduct(long actor, ProductWrite input) {
        validReferences(input, null);
        try {
            long id = insert(store.sql("""
                INSERT INTO products (code,name,category_id,default_supplier_id,purchase_price,sale_price,reorder_level,status)
                VALUES (:code,:name,:category,:supplier,:purchase,:sale,:level,:status)
                """).params(productArgs(input)));
            store.audit(actor, "PRODUCT_CREATED", "PRODUCT", id, null);
            return product(id);
        } catch (DuplicateKeyException error) {
            throw duplicate("sản phẩm");
        } catch (DataIntegrityViolationException error) {
            throw conflict("DEPENDENT_RECORDS", "Danh mục hoặc nhà cung cấp đã thay đổi.");
        }
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Product updateProduct(long actor, long id, ObjectNode updates) {
        lock("products", id);
        Product current = product(id);
        requirePresentIfSet(updates, "isActive");
        requirePresentIfSet(updates, "lowStockThreshold");
        ProductWrite input = RetailRules.patch(new ProductWrite(current.code(), current.name(),
            idValue(current.categoryId()), idValue(current.supplierId()), current.costVnd(), current.priceVnd(),
            current.lowStockThreshold(), current.isActive()), updates, ProductWrite.class, json, validator);
        validReferences(input, current);
        var args = productArgs(input);
        args.put("id", id);
        try {
            store.sql("""
                UPDATE products SET code = :code, name = :name, category_id = :category, default_supplier_id = :supplier,
                    purchase_price = :purchase, sale_price = :sale, reorder_level = :level, status = :status
                WHERE id = :id
                """).params(args).update();
        } catch (DuplicateKeyException error) {
            throw duplicate("sản phẩm");
        } catch (DataIntegrityViolationException error) {
            throw conflict("DEPENDENT_RECORDS", "Danh mục hoặc nhà cung cấp đã thay đổi.");
        }
        store.audit(actor, "PRODUCT_UPDATED", "PRODUCT", id, null);
        return product(id);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void deleteProduct(long actor, long id) {
        lock("products", id);
        Map<String, Long> args = Map.of("id", id);
        if (store.exists("SELECT 1 FROM inventory_lots WHERE product_id = :id", args)
            || store.exists("SELECT 1 FROM order_details WHERE product_id = :id", args)) {
            store.sql("UPDATE products SET status = 'ARCHIVED' WHERE id = :id").params(args).update();
            store.audit(actor, "PRODUCT_ARCHIVED", "PRODUCT", id, null);
        } else {
            store.sql("DELETE FROM products WHERE id = :id").params(args).update();
            store.audit(actor, "PRODUCT_DELETED", "PRODUCT", id, null);
        }
    }

    private void deleteReference(long actor, long id, String table, String type) {
        lock(table, id);
        try {
            store.sql("DELETE FROM " + table + " WHERE id = :id").param("id", id).update();
        } catch (DataIntegrityViolationException error) {
            throw conflict("DEPENDENT_RECORDS", "Bản ghi đã được sử dụng. Có thể đặt trạng thái ngừng hoạt động.");
        }
        store.audit(actor, type + "_DELETED", type, id, null);
    }

    private void lock(String table, long id) {
        store.sql("SELECT id FROM " + table + " WHERE id = :id FOR UPDATE")
            .param("id", id).query(Long.class).optional().orElseThrow(RetailRules::missing);
    }

    private void validReferences(ProductWrite input, Product current) {
        if ((current == null || !Objects.equals(input.categoryId(), idValue(current.categoryId())))
            && !store.exists("SELECT 1 FROM categories WHERE id = :id AND is_active = 1", Map.of("id", input.categoryId()))) {
            throw RetailRules.invalid("Danh mục không tồn tại hoặc đã ngừng hoạt động.");
        }
        if (input.supplierId() != null && (current == null || !Objects.equals(input.supplierId(), idValue(current.supplierId())))
            && !store.exists("SELECT 1 FROM suppliers WHERE id = :id AND is_active = 1", Map.of("id", input.supplierId()))) {
            throw RetailRules.invalid("Nhà cung cấp không tồn tại hoặc đã ngừng hoạt động.");
        }
    }

    private LocalDate today() {
        return LocalDate.now(clock.withZone(RetailRules.CLUB_ZONE));
    }

    private static void requirePresentIfSet(ObjectNode updates, String field) {
        if (updates.has(field) && updates.get(field).isNull()) {
            throw RetailRules.invalid("Trường " + field + " không được để trống.");
        }
    }

    private static String catalogFilter(String q, Boolean active, Map<String, Object> args) {
        var where = new StringBuilder(" WHERE 1 = 1");
        if (q != null && !q.isBlank()) {
            args.put("q", q.strip());
            where.append(" AND (LOCATE(:q,name)>0 OR LOCATE(:q,code)>0)");
        }
        if (active != null) {
            args.put("active", active);
            where.append(" AND is_active = :active");
        }
        return where.toString();
    }

    private static Map<String, Object> catalogArgs(String code, String name, Boolean active) {
        return new HashMap<>(Map.of("code", code.strip(), "name", name.strip(), "active", !Boolean.FALSE.equals(active)));
    }

    private static Map<String, Object> supplierArgs(SupplierWrite input) {
        var args = catalogArgs(input.code(), input.name(), input.isActive());
        args.put("phone", nullable(input.phone()));
        args.put("email", nullable(input.email()));
        args.put("address", nullable(input.address()));
        return args;
    }

    private static Map<String, Object> productArgs(ProductWrite input) {
        var args = new HashMap<String, Object>();
        args.put("code", input.code().strip());
        args.put("name", input.name().strip());
        args.put("category", input.categoryId());
        args.put("supplier", input.supplierId());
        args.put("purchase", money(input.costVnd(), true));
        args.put("sale", money(input.priceVnd(), false));
        args.put("level", input.lowStockThreshold() == null ? 0 : input.lowStockThreshold());
        args.put("status", Boolean.FALSE.equals(input.isActive()) ? "INACTIVE" : "ACTIVE");
        return args;
    }

    private static Category category(ResultSet row) throws SQLException {
        return new Category(row.getString("id"), row.getString("code"), row.getString("name"), row.getBoolean("is_active"));
    }

    private static Supplier supplier(ResultSet row) throws SQLException {
        return new Supplier(row.getString("id"), row.getString("code"), row.getString("name"), row.getString("phone"),
            row.getString("email"), row.getString("address"), row.getBoolean("is_active"));
    }

    private static Product product(ResultSet row) throws SQLException {
        int threshold = row.getInt("reorder_level");
        long stock = row.getLong("stock_quantity");
        return new Product(row.getString("id"), row.getString("code"), row.getString("name"), row.getString("category_id"),
            row.getString("category_name"), row.getString("default_supplier_id"), row.getString("supplier_name"),
            row.getBigDecimal("purchase_price").toPlainString(), row.getBigDecimal("sale_price").toPlainString(), stock,
            row.getObject("nearest_expiry", LocalDate.class), threshold, "ACTIVE".equals(row.getString("status")),
            stock <= threshold);
    }

    private static Long idValue(String value) {
        return value == null ? null : Long.valueOf(value);
    }

    private static com.gymmanagement.common.ApiException duplicate(String label) {
        return conflict("DUPLICATE_RESOURCE", "Mã " + label + " đã được sử dụng.");
    }
}
