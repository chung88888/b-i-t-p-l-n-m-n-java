package com.gymmanagement.commerce.food;

import static com.gymmanagement.common.SqlWrite.insert;
import static com.gymmanagement.commerce.food.FoodDtos.*;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.gymmanagement.common.PageResponse;
import com.gymmanagement.common.PhaseActor;
import jakarta.validation.Validator;
import java.math.BigDecimal;
import java.net.URI;
import java.util.List;
import java.util.Locale;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class FoodCatalog {

    private static final String ITEM_FILTER = """
        WHERE f.status <> 'ARCHIVED'
          AND (:publicOnly=FALSE OR f.status='AVAILABLE')
          AND (:available IS NULL OR (:available=TRUE AND f.status='AVAILABLE')
               OR (:available=FALSE AND f.status='UNAVAILABLE'))
          AND (:term IS NULL OR LOWER(f.name) LIKE :term ESCAPE '!' OR LOWER(f.code) LIKE :term ESCAPE '!')
          AND (:category IS NULL OR EXISTS(
            SELECT 1 FROM food_item_categories c WHERE c.food_item_id=f.id AND c.category_id=:category))
          AND (:min IS NULL OR f.calories >= :min) AND (:max IS NULL OR f.calories <= :max)
        """;

    private final JdbcClient db;
    private final ObjectMapper json;
    private final Validator validator;

    FoodCatalog(JdbcClient db, ObjectMapper json, Validator validator) {
        this.db = db;
        this.json = json;
        this.validator = validator;
    }

    @Transactional(readOnly = true)
    public PageResponse<Category> categories(PhaseActor actor, String q, Boolean active, int page, int pageSize) {
        int offset = PageResponse.offset(page, pageSize);
        Boolean isActive = actor.isOperator() ? active : Boolean.TRUE;
        String where = """
             WHERE (:active IS NULL OR is_active=:active)
               AND (:term IS NULL OR LOWER(name) LIKE :term ESCAPE '!' OR LOWER(code) LIKE :term ESCAPE '!')
            """;
        String term = like(q);
        long total = db.sql("SELECT COUNT(*) FROM food_categories" + where)
            .param("active", isActive).param("term", term).query(Long.class).single();
        var rows = db.sql("SELECT id,code,name,is_active FROM food_categories" + where + " ORDER BY name,id LIMIT :limit OFFSET :offset")
            .param("active", isActive).param("term", term).param("limit", pageSize).param("offset", offset)
            .query((r, index) -> new Category(r.getString(1), r.getString(2), r.getString(3), r.getBoolean(4))).list();
        return PageResponse.of(rows, page, pageSize, total);
    }

    public Category category(long id, PhaseActor actor) {
        Category value = category(id);
        if (!actor.isOperator() && !value.isActive()) {
            throw missing("Không tìm thấy danh mục món ăn.");
        }
        return value;
    }

    @Transactional
    public Category createCategory(CategoryWrite values, PhaseActor actor) {
        requireManager(actor);
        try {
            long id = insert(categoryParams(db.sql("INSERT INTO food_categories(code,name,is_active) VALUES (:code,:name,:active)"),
                values));
            return category(id);
        } catch (DuplicateKeyException duplicate) {
            throw conflict("DUPLICATE_RESOURCE", "Mã danh mục món ăn đã tồn tại.");
        }
    }

    @Transactional
    public Category updateCategory(long id, ObjectNode patch, PhaseActor actor) {
        requireManager(actor);
        lockRow("food_categories", id, "Không tìm thấy danh mục món ăn.");
        CategoryWrite values = merge(patch, category(id).values(), CategoryWrite.class);
        try {
            categoryParams(db.sql("UPDATE food_categories SET code=:code,name=:name,is_active=:active WHERE id=:id"), values)
                .param("id", id).update();
        } catch (DuplicateKeyException duplicate) {
            throw conflict("DUPLICATE_RESOURCE", "Mã danh mục món ăn đã tồn tại.");
        }
        return category(id);
    }

    @Transactional
    public void deleteCategory(long id, PhaseActor actor) {
        requireManager(actor);
        lockRow("food_categories", id, "Không tìm thấy danh mục món ăn.");
        try {
            db.sql("DELETE FROM food_categories WHERE id=:id").param("id", id).update();
        } catch (DataIntegrityViolationException used) {
            throw conflict("DEPENDENT_RECORDS", "Danh mục đang có món ăn. Hãy ngừng hiển thị hoặc chuyển món.");
        }
    }

    @Transactional(readOnly = true)
    public PageResponse<Item> items(PhaseActor actor, String q, Long category, BigDecimal min, BigDecimal max,
        Boolean available, int page, int pageSize) {
        int offset = PageResponse.offset(page, pageSize);
        if (!validNutritionFilter(min) || !validNutritionFilter(max)
                || min != null && max != null && min.compareTo(max) > 0 || category != null && category <= 0) {
            throw invalid("Bộ lọc món ăn không hợp lệ.");
        }
        boolean publicOnly = !actor.isOperator();
        String term = like(q);
        long total = itemFilters(db.sql("SELECT COUNT(*) FROM food_items f " + ITEM_FILTER), publicOnly, available,
            term, category, min, max).query(Long.class).single();
        List<Item> rows = itemFilters(db.sql("SELECT f.* FROM food_items f " + ITEM_FILTER
                + " ORDER BY f.name,f.id LIMIT :limit OFFSET :offset"), publicOnly, available, term, category, min, max)
            .param("limit", pageSize).param("offset", offset).query(this::readItem).list();
        return PageResponse.of(rows, page, pageSize, total);
    }

    @Transactional(readOnly = true)
    public Item item(long id, PhaseActor actor) {
        Item item = item(id);
        if (!actor.isOperator() && !item.isAvailable()) {
            throw missing("Không tìm thấy món ăn.");
        }
        return item;
    }

    @Transactional
    public Item createItem(ItemWrite values, PhaseActor actor) {
        requireManager(actor);
        validateImage(values.imageUrl());
        try {
            long id = insert(itemParams(db.sql("""
                INSERT INTO food_items(code,name,description,image_url,sale_price,calories,protein_g,carbs_g,fat_g,status,stock_quantity)
                VALUES (:code,:name,:description,:image,:price,:calories,:protein,:carbs,:fat,:status,:stock)
                """), values).param("stock", values.tracksStock() ? 0 : null));
            replaceCategories(id, values.categoryIds());
            return item(id);
        } catch (DuplicateKeyException duplicate) {
            throw conflict("DUPLICATE_RESOURCE", "Mã món ăn đã tồn tại.");
        }
    }

    @Transactional
    public Item updateItem(long id, ObjectNode patch, PhaseActor actor) {
        requireManager(actor);
        lockRow("food_items", id, "Không tìm thấy món ăn.");
        Item current = item(id);
        ItemWrite values = merge(patch, current.values(), ItemWrite.class);
        validateImage(values.imageUrl());
        if (!values.tracksStock() && current.stockQuantity() != null && current.stockQuantity() != 0) {
            throw conflict("ILLEGAL_TRANSITION", "Xuất hết tồn trước khi tắt theo dõi kho món ăn.");
        }
        Integer trackedStock = values.tracksStock() ? (current.stockQuantity() == null ? 0 : current.stockQuantity()) : null;
        try {
            itemParams(db.sql("""
                UPDATE food_items SET code=:code,name=:name,description=:description,image_url=:image,sale_price=:price,
                  calories=:calories,protein_g=:protein,carbs_g=:carbs,fat_g=:fat,status=:status,stock_quantity=:stock WHERE id=:id
                """), values).param("stock", trackedStock).param("id", id).update();
            if (!current.categoryIds().equals(values.categoryIds())) {
                replaceCategories(id, values.categoryIds());
            }
        } catch (DuplicateKeyException duplicate) {
            throw conflict("DUPLICATE_RESOURCE", "Mã món ăn đã tồn tại.");
        }
        return item(id);
    }

    @Transactional
    public void deleteItem(long id, PhaseActor actor) {
        requireManager(actor);
        lockRow("food_items", id, "Không tìm thấy món ăn.");
        try {
            db.sql("DELETE FROM food_items WHERE id=:id").param("id", id).update();
        } catch (DataIntegrityViolationException used) {
            throw conflict("DEPENDENT_RECORDS", "Món đã có đơn hàng hoặc giao dịch kho. Hãy chuyển sang ngừng bán.");
        }
    }

    Item item(long id) {
        return db.sql("SELECT f.* FROM food_items f WHERE f.id=:id AND f.status <> 'ARCHIVED'").param("id", id)
            .query(this::readItem).optional().orElseThrow(() -> missing("Không tìm thấy món ăn."));
    }

    private Item readItem(java.sql.ResultSet row, int index) throws java.sql.SQLException {
        String id = row.getString("id");
        Integer stock = row.getObject("stock_quantity", Integer.class);
        List<String> categories = db.sql("""
            SELECT category_id FROM food_item_categories WHERE food_item_id=:id ORDER BY category_id
            """).param("id", Long.valueOf(id)).query((r, rowNum) -> r.getString(1)).list();
        return new Item(id, row.getString("code"), row.getString("name"), row.getString("description"),
            row.getString("image_url"), categories, row.getBigDecimal("sale_price").toPlainString(),
            row.getBigDecimal("calories"), row.getBigDecimal("protein_g"), row.getBigDecimal("carbs_g"),
            row.getBigDecimal("fat_g"), stock != null, "AVAILABLE".equals(row.getString("status")), stock);
    }

    private Category category(long id) {
        return db.sql("SELECT id,code,name,is_active FROM food_categories WHERE id=:id").param("id", id)
            .query((r, index) -> new Category(r.getString(1), r.getString(2), r.getString(3), r.getBoolean(4)))
            .optional().orElseThrow(() -> missing("Không tìm thấy danh mục món ăn."));
    }

    private void replaceCategories(long itemId, List<String> ids) {
        List<Long> categoryIds = ids.stream().map(FoodDtos::id).distinct().sorted().toList();
        if (db.sql("SELECT COUNT(*) FROM food_categories WHERE id IN (:ids)").param("ids", categoryIds)
                .query(Long.class).single() != categoryIds.size()) {
            throw invalid("Danh mục món ăn không tồn tại.");
        }
        db.sql("DELETE FROM food_item_categories WHERE food_item_id=:id").param("id", itemId).update();
        for (long category : categoryIds) {
            db.sql("INSERT INTO food_item_categories(food_item_id,category_id) VALUES (:id,:category)")
                .param("id", itemId).param("category", category).update();
        }
    }

    private void lockRow(String table, long id, String missingMessage) {
        db.sql("SELECT id FROM " + table + " WHERE id=:id FOR UPDATE").param("id", id)
            .query(Long.class).optional().orElseThrow(() -> missing(missingMessage));
    }

    private static JdbcClient.StatementSpec categoryParams(JdbcClient.StatementSpec sql, CategoryWrite values) {
        return sql.param("code", values.code().toUpperCase(Locale.ROOT)).param("name", values.name().strip())
            .param("active", values.isActive());
    }

    private static JdbcClient.StatementSpec itemParams(JdbcClient.StatementSpec sql, ItemWrite v) {
        return sql.param("code", v.code().toUpperCase(Locale.ROOT)).param("name", v.name().strip())
            .param("description", v.description().strip()).param("image", v.imageUrl())
            .param("price", new BigDecimal(v.priceVnd())).param("calories", v.calories()).param("protein", v.proteinG())
            .param("carbs", v.carbohydrateG()).param("fat", v.fatG())
            .param("status", v.isAvailable() ? "AVAILABLE" : "UNAVAILABLE");
    }

    private static JdbcClient.StatementSpec itemFilters(JdbcClient.StatementSpec sql, boolean publicOnly,
        Boolean available, String term, Long category, BigDecimal min, BigDecimal max) {
        return sql.param("publicOnly", publicOnly).param("available", available).param("term", term)
            .param("category", category).param("min", min).param("max", max);
    }

    private <T> T merge(ObjectNode patch, T current, Class<T> type) {
        ObjectNode values = json.valueToTree(current);
        var fields = patch.fields();
        while (fields.hasNext()) {
            var field = fields.next();
            if (!values.has(field.getKey())) {
                throw invalid("Trường cập nhật không hợp lệ.");
            }
            values.set(field.getKey(), field.getValue());
        }
        try {
            T next = json.treeToValue(values, type);
            var errors = validator.validate(next);
            if (!errors.isEmpty()) {
                throw invalid("Thông tin " + errors.iterator().next().getPropertyPath() + " không hợp lệ.");
            }
            return next;
        } catch (JsonProcessingException malformed) {
            throw invalid("Dữ liệu cập nhật không hợp lệ.");
        }
    }

    private static void validateImage(String input) {
        if (input == null) {
            return;
        }
        try {
            URI uri = URI.create(input);
            boolean local = input.startsWith("/") && !input.startsWith("//") && uri.getRawAuthority() == null;
            boolean remote = ("http".equalsIgnoreCase(uri.getScheme()) || "https".equalsIgnoreCase(uri.getScheme()))
                && uri.getHost() != null && uri.getRawUserInfo() == null;
            if (local || remote) {
                return;
            }
        } catch (IllegalArgumentException malformed) {
            // Report a validation error without reflecting untrusted input.
        }
        throw invalid("Ảnh món ăn phải là đường dẫn cùng website hoặc URL HTTP(S).");
    }

    private static String like(String input) {
        if (input == null || input.isBlank()) {
            return null;
        }
        if (input.length() > 180) {
            throw invalid("Từ khóa tìm kiếm quá dài.");
        }
        return "%" + input.strip().toLowerCase(Locale.ROOT).replace("!", "!!").replace("%", "!%").replace("_", "!_") + "%";
    }

    private static boolean validNutritionFilter(BigDecimal amount) {
        return amount == null || (amount.signum() >= 0 && amount.scale() <= 2
            && (long) amount.precision() - amount.scale() <= 8);
    }

    private static void requireManager(PhaseActor actor) {
        if (!actor.managesClub()) {
            throw forbidden();
        }
    }
}
