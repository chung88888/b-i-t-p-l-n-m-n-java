CREATE TABLE categories (
    id BIGINT NOT NULL AUTO_INCREMENT,
    code VARCHAR(48) NOT NULL,
    name VARCHAR(160) NOT NULL,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    UNIQUE KEY uq_categories_code (code),
    CONSTRAINT ck_categories_active CHECK (is_active IN (0, 1))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE suppliers (
    id BIGINT NOT NULL AUTO_INCREMENT,
    code VARCHAR(48) NOT NULL,
    name VARCHAR(160) NOT NULL,
    phone VARCHAR(32),
    email VARCHAR(254),
    address VARCHAR(255),
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    UNIQUE KEY uq_suppliers_code (code),
    CONSTRAINT ck_suppliers_active CHECK (is_active IN (0, 1))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE products (
    id BIGINT NOT NULL AUTO_INCREMENT,
    category_id BIGINT NOT NULL,
    default_supplier_id BIGINT,
    code VARCHAR(48) NOT NULL,
    name VARCHAR(160) NOT NULL,
    purchase_price DECIMAL(19,0) NOT NULL,
    sale_price DECIMAL(19,0) NOT NULL,
    reorder_level INT NOT NULL DEFAULT 0,
    status VARCHAR(20) CHARACTER SET ascii COLLATE ascii_bin NOT NULL DEFAULT 'ACTIVE',
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    UNIQUE KEY uq_products_code (code),
    KEY ix_products_category_status_name (category_id, status, name),
    CONSTRAINT fk_products_category FOREIGN KEY (category_id) REFERENCES categories (id),
    CONSTRAINT fk_products_supplier FOREIGN KEY (default_supplier_id) REFERENCES suppliers (id),
    CONSTRAINT ck_products_prices CHECK (purchase_price >= 0 AND sale_price > 0),
    CONSTRAINT ck_products_reorder_level CHECK (reorder_level >= 0),
    CONSTRAINT ck_products_status CHECK (status IN ('ACTIVE', 'INACTIVE', 'ARCHIVED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE inventory_lots (
    id BIGINT NOT NULL AUTO_INCREMENT,
    product_id BIGINT NOT NULL,
    supplier_id BIGINT,
    lot_code VARCHAR(48) NOT NULL,
    received_at DATETIME(6) NOT NULL,
    expires_on DATE,
    unit_cost DECIMAL(19,0) NOT NULL,
    quantity_available INT NOT NULL DEFAULT 0,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    UNIQUE KEY uq_inventory_lots_product_code (product_id, lot_code),
    KEY ix_inventory_lots_fefo (product_id, expires_on, id),
    CONSTRAINT fk_inventory_lots_product FOREIGN KEY (product_id) REFERENCES products (id),
    CONSTRAINT fk_inventory_lots_supplier FOREIGN KEY (supplier_id) REFERENCES suppliers (id),
    CONSTRAINT ck_inventory_lots_cost CHECK (unit_cost >= 0),
    CONSTRAINT ck_inventory_lots_quantity CHECK (quantity_available >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE orders (
    id BIGINT NOT NULL AUTO_INCREMENT,
    member_id BIGINT,
    created_by_user_id BIGINT NOT NULL,
    order_no VARCHAR(48) NOT NULL,
    status VARCHAR(20) CHARACTER SET ascii COLLATE ascii_bin NOT NULL DEFAULT 'PENDING',
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    UNIQUE KEY uq_orders_number (order_no),
    KEY ix_orders_status_created (status, created_at, id),
    KEY ix_orders_member_created (member_id, created_at, id),
    CONSTRAINT fk_orders_member FOREIGN KEY (member_id) REFERENCES members (id),
    CONSTRAINT fk_orders_actor FOREIGN KEY (created_by_user_id) REFERENCES users (id),
    CONSTRAINT ck_orders_status CHECK (status IN ('PENDING', 'COMPLETED', 'CANCELLED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE order_details (
    id BIGINT NOT NULL AUTO_INCREMENT,
    order_id BIGINT NOT NULL,
    product_id BIGINT NOT NULL,
    product_name VARCHAR(160) NOT NULL,
    unit_price DECIMAL(19,0) NOT NULL,
    quantity INT NOT NULL,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    UNIQUE KEY uq_order_details_order_product (order_id, product_id),
    CONSTRAINT fk_order_details_order FOREIGN KEY (order_id) REFERENCES orders (id),
    CONSTRAINT fk_order_details_product FOREIGN KEY (product_id) REFERENCES products (id),
    CONSTRAINT ck_order_details_unit_price CHECK (unit_price > 0),
    CONSTRAINT ck_order_details_quantity CHECK (quantity > 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE inventory_transactions (
    id BIGINT NOT NULL AUTO_INCREMENT,
    lot_id BIGINT NOT NULL,
    order_detail_id BIGINT,
    recorded_by_user_id BIGINT NOT NULL,
    type VARCHAR(20) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    quantity_delta INT NOT NULL,
    unit_cost DECIMAL(19,0) NOT NULL,
    note VARCHAR(500),
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    UNIQUE KEY uq_inventory_transactions_sale_lot (order_detail_id, lot_id),
    KEY ix_inventory_transactions_lot_time (lot_id, created_at, id),
    CONSTRAINT fk_inventory_transactions_lot FOREIGN KEY (lot_id) REFERENCES inventory_lots (id),
    CONSTRAINT fk_inventory_transactions_detail FOREIGN KEY (order_detail_id) REFERENCES order_details (id),
    CONSTRAINT fk_inventory_transactions_actor FOREIGN KEY (recorded_by_user_id) REFERENCES users (id),
    CONSTRAINT ck_inventory_transactions_cost CHECK (unit_cost >= 0),
    CONSTRAINT ck_inventory_transactions_delta CHECK (
        (type = 'RECEIPT' AND quantity_delta > 0 AND order_detail_id IS NULL)
        OR (type = 'ISSUE' AND quantity_delta < 0 AND order_detail_id IS NULL)
        OR (type = 'ADJUSTMENT' AND quantity_delta <> 0 AND order_detail_id IS NULL)
        OR (type = 'SALE' AND quantity_delta < 0 AND order_detail_id IS NOT NULL)
    )
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE food_categories (
    id BIGINT NOT NULL AUTO_INCREMENT,
    code VARCHAR(48) NOT NULL,
    name VARCHAR(160) NOT NULL,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    UNIQUE KEY uq_food_categories_code (code),
    CONSTRAINT ck_food_categories_active CHECK (is_active IN (0, 1))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE food_items (
    id BIGINT NOT NULL AUTO_INCREMENT,
    code VARCHAR(48) NOT NULL,
    name VARCHAR(160) NOT NULL,
    image_url VARCHAR(2048),
    description TEXT NOT NULL,
    sale_price DECIMAL(19,0) NOT NULL,
    calories DECIMAL(10,2) NOT NULL,
    protein_g DECIMAL(10,2) NOT NULL,
    carbs_g DECIMAL(10,2) NOT NULL,
    fat_g DECIMAL(10,2) NOT NULL,
    status VARCHAR(20) CHARACTER SET ascii COLLATE ascii_bin NOT NULL DEFAULT 'AVAILABLE',
    stock_quantity INT,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    UNIQUE KEY uq_food_items_code (code),
    KEY ix_food_items_status_calories (status, calories, id),
    KEY ix_food_items_name (name, id),
    CONSTRAINT ck_food_items_price CHECK (sale_price > 0),
    CONSTRAINT ck_food_items_nutrition CHECK (calories >= 0 AND protein_g >= 0 AND carbs_g >= 0 AND fat_g >= 0),
    CONSTRAINT ck_food_items_stock CHECK (stock_quantity IS NULL OR stock_quantity >= 0),
    CONSTRAINT ck_food_items_status CHECK (status IN ('AVAILABLE', 'UNAVAILABLE', 'ARCHIVED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE food_item_categories (
    food_item_id BIGINT NOT NULL,
    category_id BIGINT NOT NULL,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    PRIMARY KEY (food_item_id, category_id),
    KEY ix_food_item_categories_category_item (category_id, food_item_id),
    CONSTRAINT fk_food_item_categories_item FOREIGN KEY (food_item_id) REFERENCES food_items (id) ON DELETE CASCADE,
    CONSTRAINT fk_food_item_categories_category FOREIGN KEY (category_id) REFERENCES food_categories (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE food_orders (
    id BIGINT NOT NULL AUTO_INCREMENT,
    member_id BIGINT NOT NULL,
    created_by_user_id BIGINT NOT NULL,
    order_no VARCHAR(48) NOT NULL,
    pickup_at DATETIME(6) NOT NULL,
    status VARCHAR(20) CHARACTER SET ascii COLLATE ascii_bin NOT NULL DEFAULT 'PENDING',
    status_changed_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    UNIQUE KEY uq_food_orders_number (order_no),
    KEY ix_food_orders_member_created (member_id, created_at, id),
    KEY ix_food_orders_status_pickup (status, pickup_at, id),
    CONSTRAINT fk_food_orders_member FOREIGN KEY (member_id) REFERENCES members (id),
    CONSTRAINT fk_food_orders_actor FOREIGN KEY (created_by_user_id) REFERENCES users (id),
    CONSTRAINT ck_food_orders_status CHECK (status IN (
        'PENDING', 'CONFIRMED', 'PREPARING', 'READY', 'COMPLETED', 'CANCELLED'
    ))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE food_order_details (
    id BIGINT NOT NULL AUTO_INCREMENT,
    food_order_id BIGINT NOT NULL,
    food_item_id BIGINT NOT NULL,
    food_name VARCHAR(160) NOT NULL,
    unit_price DECIMAL(19,0) NOT NULL,
    quantity INT NOT NULL,
    calories DECIMAL(10,2) NOT NULL,
    protein_g DECIMAL(10,2) NOT NULL,
    carbs_g DECIMAL(10,2) NOT NULL,
    fat_g DECIMAL(10,2) NOT NULL,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    UNIQUE KEY uq_food_order_details_order_item (food_order_id, food_item_id),
    UNIQUE KEY uq_food_order_details_id_item (id, food_item_id),
    CONSTRAINT fk_food_order_details_order FOREIGN KEY (food_order_id) REFERENCES food_orders (id),
    CONSTRAINT fk_food_order_details_item FOREIGN KEY (food_item_id) REFERENCES food_items (id),
    CONSTRAINT ck_food_order_details_price CHECK (unit_price > 0),
    CONSTRAINT ck_food_order_details_quantity CHECK (quantity > 0),
    CONSTRAINT ck_food_order_details_nutrition CHECK (calories >= 0 AND protein_g >= 0 AND carbs_g >= 0 AND fat_g >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE food_inventory_transactions (
    id BIGINT NOT NULL AUTO_INCREMENT,
    food_item_id BIGINT NOT NULL,
    food_order_detail_id BIGINT,
    recorded_by_user_id BIGINT NOT NULL,
    quantity_delta INT NOT NULL,
    type VARCHAR(20) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    note VARCHAR(500),
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    UNIQUE KEY uq_food_inventory_transactions_sale (food_order_detail_id),
    KEY ix_food_inventory_transactions_item_time (food_item_id, created_at, id),
    CONSTRAINT fk_food_inventory_transactions_item FOREIGN KEY (food_item_id) REFERENCES food_items (id),
    CONSTRAINT fk_food_inventory_transactions_detail_item FOREIGN KEY (food_order_detail_id, food_item_id)
        REFERENCES food_order_details (id, food_item_id),
    CONSTRAINT fk_food_inventory_transactions_actor FOREIGN KEY (recorded_by_user_id) REFERENCES users (id),
    CONSTRAINT ck_food_inventory_transactions_delta CHECK (
        (type = 'RECEIPT' AND quantity_delta > 0 AND food_order_detail_id IS NULL)
        OR (type = 'ISSUE' AND quantity_delta < 0 AND food_order_detail_id IS NULL)
        OR (type = 'ADJUSTMENT' AND quantity_delta <> 0 AND food_order_detail_id IS NULL)
        OR (type = 'SALE' AND quantity_delta < 0 AND food_order_detail_id IS NOT NULL)
    )
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
