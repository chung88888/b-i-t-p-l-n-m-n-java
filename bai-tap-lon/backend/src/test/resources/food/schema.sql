CREATE TABLE club_opening_hours (
    weekday INT NOT NULL,
    opens_minute INT NOT NULL,
    closes_minute INT NOT NULL
);
INSERT INTO club_opening_hours VALUES (1,0,1440),(2,0,1440),(3,0,1440),(4,0,1440),(5,0,1440),(6,0,1440),(7,0,1440);
CREATE TABLE food_categories (
    id BIGINT AUTO_INCREMENT PRIMARY KEY, code VARCHAR(48) NOT NULL UNIQUE,
    name VARCHAR(160) NOT NULL, is_active BOOLEAN NOT NULL DEFAULT TRUE
);
CREATE TABLE food_items (
    id BIGINT AUTO_INCREMENT PRIMARY KEY, code VARCHAR(48) NOT NULL UNIQUE,
    name VARCHAR(160) NOT NULL, image_url VARCHAR(2048), description VARCHAR(4000) NOT NULL,
    sale_price DECIMAL(19,0) NOT NULL, calories DECIMAL(10,2), protein_g DECIMAL(10,2),
    carbs_g DECIMAL(10,2), fat_g DECIMAL(10,2), status VARCHAR(20) NOT NULL,
    stock_quantity INT CHECK (stock_quantity >= 0)
);
CREATE TABLE food_item_categories (
    food_item_id BIGINT REFERENCES food_items(id) ON DELETE CASCADE,
    category_id BIGINT REFERENCES food_categories(id), PRIMARY KEY(food_item_id,category_id)
);
CREATE TABLE food_orders (
    id BIGINT AUTO_INCREMENT PRIMARY KEY, member_id BIGINT NOT NULL REFERENCES members(id),
    created_by_user_id BIGINT NOT NULL REFERENCES users(id), order_no VARCHAR(48) UNIQUE,
    pickup_at TIMESTAMP(6) NOT NULL, status VARCHAR(20) NOT NULL,
    status_changed_at TIMESTAMP(6) NOT NULL, created_at TIMESTAMP(6) DEFAULT CURRENT_TIMESTAMP NOT NULL
);
CREATE TABLE food_order_details (
    id BIGINT AUTO_INCREMENT PRIMARY KEY, food_order_id BIGINT REFERENCES food_orders(id),
    food_item_id BIGINT REFERENCES food_items(id), food_name VARCHAR(160) NOT NULL, unit_price DECIMAL(19,0) NOT NULL,
    quantity INT NOT NULL, calories DECIMAL(10,2), protein_g DECIMAL(10,2), carbs_g DECIMAL(10,2), fat_g DECIMAL(10,2),
    UNIQUE(food_order_id,food_item_id)
);
CREATE TABLE food_inventory_transactions (
    id BIGINT AUTO_INCREMENT PRIMARY KEY, food_item_id BIGINT REFERENCES food_items(id),
    food_order_detail_id BIGINT UNIQUE REFERENCES food_order_details(id),
    recorded_by_user_id BIGINT REFERENCES users(id), quantity_delta INT NOT NULL,
    type VARCHAR(20) NOT NULL, note VARCHAR(500), created_at TIMESTAMP(6) DEFAULT CURRENT_TIMESTAMP NOT NULL
);
CREATE TABLE orders (id BIGINT PRIMARY KEY, member_id BIGINT REFERENCES members(id));
ALTER TABLE invoices ADD order_id BIGINT REFERENCES orders(id);
ALTER TABLE invoices ADD food_order_id BIGINT UNIQUE REFERENCES food_orders(id);
ALTER TABLE invoices ADD total_amount DECIMAL(19,0);
ALTER TABLE invoices ADD invoice_no VARCHAR(48);
ALTER TABLE invoices ADD revenue_category VARCHAR(16);
ALTER TABLE invoices ADD issued_at TIMESTAMP(6);
ALTER TABLE invoices ALTER COLUMN status SET DEFAULT 'OPEN';
CREATE TABLE payments (
    id BIGINT AUTO_INCREMENT PRIMARY KEY, invoice_id BIGINT REFERENCES invoices(id),
    recorded_by_user_id BIGINT REFERENCES users(id), amount DECIMAL(19,0), method VARCHAR(24),
    status VARCHAR(20), confirmed_at TIMESTAMP(6), idempotency_key VARCHAR(128),
    request_fingerprint CHAR(64), reference VARCHAR(120), UNIQUE(invoice_id,idempotency_key)
);
CREATE TABLE debts (id BIGINT AUTO_INCREMENT PRIMARY KEY, invoice_id BIGINT REFERENCES invoices(id), status VARCHAR(16));
CREATE TABLE notifications (
    id BIGINT AUTO_INCREMENT PRIMARY KEY, recipient_user_id BIGINT REFERENCES users(id),
    type VARCHAR(48), title VARCHAR(180), message VARCHAR(1000), related_object_type VARCHAR(48),
    related_object_id BIGINT, dedupe_key VARCHAR(128), UNIQUE(recipient_user_id,dedupe_key)
);
ALTER TABLE audit_logs ADD metadata VARCHAR(4096);
ALTER TABLE member_memberships ADD predecessor_id BIGINT;
ALTER TABLE membership_transactions ADD type VARCHAR(20);
