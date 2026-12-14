-- Dữ liệu hư cấu cho schema demo mới, sau Flyway. Chạy bằng một kết nối MySQL.
SET NAMES utf8mb4;
SET time_zone = '+00:00';
START TRANSACTION;

SET @demo_now = UTC_TIMESTAMP(6);
SET @demo_today = DATE(DATE_ADD(CAST(@demo_now AS DATETIME(6)), INTERVAL 7 HOUR));

INSERT INTO users (email, password_hash, display_name) VALUES
    ('admin@fitzone.example', '$2b$12$LDokANhwXYpf4LIzWfzNPOgDuKMSIjIosOwPXqU3tZff2/.viz3MG', 'Quản trị FitZone'),
    ('manager@fitzone.example', '$2b$12$Bvs8pG1KqiyVPX38Bn.AguOWeXqRKlFWwQQZk4hicj/eOEiba/kf2', 'Quản lý FitZone'),
    ('staff@fitzone.example', '$2b$12$9khma5KaWnA8NQbU9InIs.23zruI2uW4hxMeofuxJKn3mPuwS5vre', 'Nhân viên quầy'),
    ('trainer@fitzone.example', '$2b$12$9GIa6oLVQ54fJGpaieLwu.a2DDKFu9E2OLnlHw3vvouexUbqOF23W', 'Nguyễn Minh Anh'),
    ('member@fitzone.example', '$2b$12$0F9apJHpUL5L0QexGNxCbOt8QW99QXrIfWSFksAsuWmjsl.yxswRe', 'Phạm Bảo Ngọc');

SET @demo_admin = (SELECT id FROM users WHERE email = 'admin@fitzone.example');
SET @demo_manager = (SELECT id FROM users WHERE email = 'manager@fitzone.example');
SET @demo_staff = (SELECT id FROM users WHERE email = 'staff@fitzone.example');
SET @demo_trainer_user = (SELECT id FROM users WHERE email = 'trainer@fitzone.example');
SET @demo_member_user = (SELECT id FROM users WHERE email = 'member@fitzone.example');

INSERT INTO user_roles (user_id, role_id)
SELECT CASE code
        WHEN 'ADMIN' THEN @demo_admin
        WHEN 'MANAGER' THEN @demo_manager
        WHEN 'STAFF' THEN @demo_staff
        WHEN 'TRAINER' THEN @demo_trainer_user
        WHEN 'MEMBER' THEN @demo_member_user
    END, id
FROM roles;

INSERT INTO staff_task_grants (user_id, capability, granted_by_user_id) VALUES
    (@demo_staff, 'CHECKIN_WRITE', @demo_admin),
    (@demo_staff, 'INVENTORY_WRITE', @demo_admin),
    (@demo_staff, 'POS_WRITE', @demo_admin),
    (@demo_staff, 'FOOD_ORDERS_MANAGE', @demo_admin),
    (@demo_staff, 'PAYMENTS_CONFIRM', @demo_admin),
    (@demo_staff, 'HEALTH_RECORDS_WRITE', @demo_admin);

INSERT INTO employees (user_id, code, job_title, hired_on) VALUES
    (@demo_manager, 'NS-DEMO-001', 'Quản lý vận hành', DATE_SUB(CAST(@demo_today AS DATE), INTERVAL 2 YEAR)),
    (@demo_staff, 'NS-DEMO-002', 'Nhân viên quầy', DATE_SUB(CAST(@demo_today AS DATE), INTERVAL 1 YEAR)),
    (@demo_trainer_user, 'NS-DEMO-003', 'Huấn luyện viên', DATE_SUB(CAST(@demo_today AS DATE), INTERVAL 1 YEAR));

INSERT INTO gym_settings (setting_key, setting_value, updated_by_user_id) VALUES
    ('name', JSON_QUOTE('FITZONE GYM & YOGA'), @demo_admin),
    ('timezone', JSON_QUOTE('Asia/Ho_Chi_Minh'), @demo_admin),
    ('expiryReminderDays', '7', @demo_admin);

INSERT INTO club_opening_hours (weekday, opens_minute, closes_minute, updated_by_user_id) VALUES
    (1, 360, 1320, @demo_admin), (2, 360, 1320, @demo_admin), (3, 360, 1320, @demo_admin),
    (4, 360, 1320, @demo_admin), (5, 360, 1320, @demo_admin), (6, 360, 1320, @demo_admin),
    (7, 360, 1320, @demo_admin);

INSERT INTO members (user_id, code, full_name, phone, email, joined_on) VALUES
    (@demo_member_user, 'FIT-DEMO-001', 'Phạm Bảo Ngọc', '0900000001', 'member@fitzone.example', DATE_SUB(CAST(@demo_today AS DATE), INTERVAL 60 DAY)),
    (NULL, 'FIT-DEMO-002', 'Trần Gia Hân', '0900000002', 'hoi-vien-2@fitzone.example', DATE_SUB(CAST(@demo_today AS DATE), INTERVAL 25 DAY)),
    (NULL, 'FIT-DEMO-003', 'Vũ Hải Đăng', '0900000003', 'hoi-vien-3@fitzone.example', DATE_SUB(CAST(@demo_today AS DATE), INTERVAL 90 DAY)),
    (NULL, 'FIT-DEMO-004', 'Lê Ngọc Mai', '0900000004', 'hoi-vien-4@fitzone.example', DATE_SUB(CAST(@demo_today AS DATE), INTERVAL 35 DAY)),
    (NULL, 'FIT-DEMO-005', 'Đỗ Thành Đạt', '0900000005', 'hoi-vien-5@fitzone.example', DATE_SUB(CAST(@demo_today AS DATE), INTERVAL 28 DAY));

SET @demo_member = (SELECT id FROM members WHERE code = 'FIT-DEMO-001');
SET @demo_second = (SELECT id FROM members WHERE code = 'FIT-DEMO-002');
SET @demo_expired = (SELECT id FROM members WHERE code = 'FIT-DEMO-003');
SET @demo_frozen = (SELECT id FROM members WHERE code = 'FIT-DEMO-004');
SET @demo_debtor = (SELECT id FROM members WHERE code = 'FIT-DEMO-005');

INSERT INTO membership_plans (code, name, description, duration_value, duration_unit, list_price, pt_session_limit) VALUES
    ('GYM-1M', 'Gym 1 tháng', 'Sử dụng khu gym và lớp Gym nhóm.', 1, 'MONTH', 450000, NULL),
    ('GYM-3M', 'Gym 3 tháng', 'Sử dụng khu gym và lớp Gym nhóm.', 3, 'MONTH', 1200000, NULL),
    ('GYM-6M', 'Gym 6 tháng', 'Sử dụng khu gym và lớp Gym nhóm.', 6, 'MONTH', 2200000, NULL),
    ('GYM-12M', 'Gym 12 tháng', 'Sử dụng khu gym và lớp Gym nhóm.', 12, 'MONTH', 3900000, NULL),
    ('YOGA-1M', 'Yoga 1 tháng', 'Đăng ký các lớp Yoga còn chỗ.', 1, 'MONTH', 650000, NULL),
    ('YOGA-3M', 'Yoga 3 tháng', 'Đăng ký các lớp Yoga còn chỗ.', 3, 'MONTH', 1750000, NULL),
    ('COMBO-1M', 'Gym + Yoga', 'Tập Gym, Yoga và các lớp nhóm.', 1, 'MONTH', 790000, NULL),
    ('PT-8', 'PT cá nhân 8 buổi', 'Gói huấn luyện cá nhân gồm tám buổi.', 2, 'MONTH', 2400000, 8);

INSERT INTO membership_plan_entitlements (plan_id, service_code)
SELECT id, 'GYM' FROM membership_plans WHERE code IN ('GYM-1M', 'GYM-3M', 'GYM-6M', 'GYM-12M', 'COMBO-1M')
UNION ALL SELECT id, 'GROUP_GYM' FROM membership_plans WHERE code IN ('GYM-1M', 'GYM-3M', 'GYM-6M', 'GYM-12M', 'COMBO-1M')
UNION ALL SELECT id, 'YOGA' FROM membership_plans WHERE code IN ('YOGA-1M', 'YOGA-3M', 'COMBO-1M')
UNION ALL SELECT id, 'ZUMBA' FROM membership_plans WHERE code = 'COMBO-1M'
UNION ALL SELECT id, 'BOXING' FROM membership_plans WHERE code = 'COMBO-1M'
UNION ALL SELECT id, 'PT' FROM membership_plans WHERE code = 'PT-8';

INSERT INTO member_memberships (member_id, plan_id, starts_on, ends_on_exclusive, status, session_limit, plan_snapshot)
SELECT demo.member_id, plan.id, demo.starts_on, demo.ends_on, demo.status, plan.pt_session_limit,
    JSON_OBJECT(
        'code', plan.code, 'name', plan.name, 'priceVnd', CAST(plan.list_price AS CHAR),
        'durationValue', plan.duration_value, 'durationUnit', plan.duration_unit,
        'serviceCodes', (SELECT JSON_ARRAYAGG(service_code) FROM membership_plan_entitlements WHERE plan_id = plan.id),
        'accessWindows', JSON_ARRAY(), 'ptSessions', plan.pt_session_limit
    )
FROM (
    SELECT @demo_member AS member_id, 'COMBO-1M' AS plan_code, DATE_SUB(CAST(@demo_today AS DATE), INTERVAL 15 DAY) AS starts_on,
        DATE_ADD(DATE_SUB(CAST(@demo_today AS DATE), INTERVAL 15 DAY), INTERVAL 1 MONTH) AS ends_on, 'ACTIVE' AS status
    UNION ALL SELECT @demo_member, 'PT-8', DATE_SUB(CAST(@demo_today AS DATE), INTERVAL 10 DAY),
        DATE_ADD(DATE_SUB(CAST(@demo_today AS DATE), INTERVAL 10 DAY), INTERVAL 2 MONTH), 'ACTIVE'
    UNION ALL SELECT @demo_second, 'YOGA-1M', DATE_SUB(CAST(@demo_today AS DATE), INTERVAL 25 DAY),
        DATE_ADD(DATE_SUB(CAST(@demo_today AS DATE), INTERVAL 25 DAY), INTERVAL 1 MONTH), 'ACTIVE'
    UNION ALL SELECT @demo_expired, 'GYM-1M', DATE_SUB(DATE_SUB(CAST(@demo_today AS DATE), INTERVAL 5 DAY), INTERVAL 1 MONTH),
        DATE_SUB(CAST(@demo_today AS DATE), INTERVAL 5 DAY), 'ACTIVE'
    UNION ALL SELECT @demo_frozen, 'GYM-1M', DATE_SUB(CAST(@demo_today AS DATE), INTERVAL 25 DAY),
        DATE_ADD(DATE_ADD(DATE_SUB(CAST(@demo_today AS DATE), INTERVAL 25 DAY), INTERVAL 1 MONTH), INTERVAL 5 DAY), 'ACTIVE'
    UNION ALL SELECT @demo_debtor, 'GYM-3M', CAST(@demo_today AS DATE), DATE_ADD(CAST(@demo_today AS DATE), INTERVAL 3 MONTH), 'PENDING_PAYMENT'
) AS demo
JOIN membership_plans AS plan ON plan.code = demo.plan_code;

SET @demo_combo = (
    SELECT m.id FROM member_memberships AS m JOIN membership_plans AS p ON p.id=m.plan_id
    WHERE m.member_id=@demo_member AND p.code='COMBO-1M'
);
SET @demo_pt_pack = (
    SELECT m.id FROM member_memberships AS m JOIN membership_plans AS p ON p.id=m.plan_id
    WHERE m.member_id=@demo_member AND p.code='PT-8'
);
SET @demo_yoga = (SELECT id FROM member_memberships WHERE member_id = @demo_second);
SET @demo_frozen_pack = (SELECT id FROM member_memberships WHERE member_id = @demo_frozen);

INSERT INTO membership_transactions (membership_id, actor_id, type, effective_on, event_payload, created_at, updated_at)
SELECT id, @demo_staff, 'PURCHASE', starts_on, JSON_OBJECT('source','demo'),
    LEAST(CAST(@demo_now AS DATETIME(6)), TIMESTAMP(starts_on, '02:00:00')), LEAST(CAST(@demo_now AS DATETIME(6)), TIMESTAMP(starts_on, '02:00:00'))
FROM member_memberships
WHERE member_id IN (@demo_member, @demo_second, @demo_expired, @demo_frozen, @demo_debtor);

INSERT INTO membership_freezes (membership_id, starts_on, ends_on_exclusive)
VALUES (@demo_frozen_pack, DATE_SUB(CAST(@demo_today AS DATE), INTERVAL 2 DAY), DATE_ADD(CAST(@demo_today AS DATE), INTERVAL 3 DAY));

INSERT INTO membership_transactions (membership_id, actor_id, type, effective_on, reason, event_payload, created_at, updated_at)
VALUES (@demo_frozen_pack, @demo_staff, 'FREEZE', DATE_SUB(CAST(@demo_today AS DATE), INTERVAL 2 DAY), 'Nghỉ cá nhân',
    JSON_OBJECT('requestedDays', 5), DATE_SUB(CAST(@demo_now AS DATETIME(6)), INTERVAL 2 DAY), DATE_SUB(CAST(@demo_now AS DATETIME(6)), INTERVAL 2 DAY));

INSERT INTO trainers (user_id, code, full_name, email, specialties, years_experience) VALUES
    (@demo_trainer_user, 'PT-DEMO-001', 'Nguyễn Minh Anh', 'trainer@fitzone.example',
        JSON_ARRAY('Yoga', 'Huấn luyện cá nhân', 'Gym nhóm'), 6),
    (NULL, 'PT-DEMO-002', 'Lâm Quốc Bảo', 'pt-2@fitzone.example',
        JSON_ARRAY('Boxing', 'Zumba'), 4);
SET @demo_trainer = (SELECT id FROM trainers WHERE code = 'PT-DEMO-001');
SET @demo_alt_trainer = (SELECT id FROM trainers WHERE code = 'PT-DEMO-002');

INSERT INTO trainer_assignments (trainer_id, member_id, starts_on)
VALUES (@demo_trainer, @demo_member, DATE_SUB(CAST(@demo_today AS DATE), INTERVAL 10 DAY));

INSERT INTO trainer_compensation_settings (trainer_id, effective_from, monthly_base_salary, pt_commission_rate) VALUES
    (@demo_trainer, DATE_SUB(CAST(@demo_today AS DATE), INTERVAL 3 MONTH), 8500000, 20),
    (@demo_alt_trainer, DATE_SUB(CAST(@demo_today AS DATE), INTERVAL 3 MONTH), 7200000, 15);

INSERT INTO rooms (code, name, capacity) VALUES
    ('YOGA-A', 'Phòng Yoga Ánh Dương', 16),
    ('GROUP-A', 'Phòng tập nhóm', 18),
    ('PT-A', 'Phòng huấn luyện cá nhân', 4);
SET @demo_yoga_room = (SELECT id FROM rooms WHERE code = 'YOGA-A');
SET @demo_group_room = (SELECT id FROM rooms WHERE code = 'GROUP-A');
SET @demo_pt_room = (SELECT id FROM rooms WHERE code = 'PT-A');

INSERT INTO trainer_schedules (trainer_id, starts_at, ends_at)
SELECT trainers.id, TIMESTAMP(DATE_ADD(CAST(@demo_today AS DATE), INTERVAL offsets.day_offset DAY), '02:00:00'),
    TIMESTAMP(DATE_ADD(CAST(@demo_today AS DATE), INTERVAL offsets.day_offset DAY), '13:00:00')
FROM trainers
CROSS JOIN (
    SELECT -6 AS day_offset UNION ALL SELECT -2 UNION ALL SELECT 1 UNION ALL SELECT 2
    UNION ALL SELECT 3 UNION ALL SELECT 4 UNION ALL SELECT 5 UNION ALL SELECT 6
) AS offsets
WHERE trainers.id IN (@demo_trainer, @demo_alt_trainer);

INSERT INTO classes (trainer_id, room_id, name, class_type, starts_at, ends_at, capacity, status) VALUES
    (@demo_trainer, @demo_yoga_room, 'Yoga sau giờ làm', 'YOGA',
        TIMESTAMP(DATE_ADD(CAST(@demo_today AS DATE), INTERVAL 1 DAY), '11:00:00'), TIMESTAMP(DATE_ADD(CAST(@demo_today AS DATE), INTERVAL 1 DAY), '11:50:00'), 2, 'SCHEDULED'),
    (@demo_alt_trainer, @demo_group_room, 'Zumba hứng khởi', 'ZUMBA',
        TIMESTAMP(DATE_ADD(CAST(@demo_today AS DATE), INTERVAL 2 DAY), '11:00:00'), TIMESTAMP(DATE_ADD(CAST(@demo_today AS DATE), INTERVAL 2 DAY), '11:45:00'), 16, 'SCHEDULED'),
    (@demo_alt_trainer, @demo_group_room, 'Boxing cơ bản', 'BOXING',
        TIMESTAMP(DATE_ADD(CAST(@demo_today AS DATE), INTERVAL 3 DAY), '10:00:00'), TIMESTAMP(DATE_ADD(CAST(@demo_today AS DATE), INTERVAL 3 DAY), '10:45:00'), 12, 'SCHEDULED'),
    (@demo_trainer, @demo_group_room, 'Gym nhóm toàn thân', 'GROUP_GYM',
        TIMESTAMP(DATE_ADD(CAST(@demo_today AS DATE), INTERVAL 4 DAY), '11:00:00'), TIMESTAMP(DATE_ADD(CAST(@demo_today AS DATE), INTERVAL 4 DAY), '12:00:00'), 15, 'SCHEDULED'),
    (@demo_trainer, @demo_yoga_room, 'Yoga thư giãn', 'YOGA',
        TIMESTAMP(DATE_SUB(CAST(@demo_today AS DATE), INTERVAL 2 DAY), '11:00:00'), TIMESTAMP(DATE_SUB(CAST(@demo_today AS DATE), INTERVAL 2 DAY), '11:50:00'), 14, 'COMPLETED');

INSERT INTO class_bookings (class_id, member_id, membership_id, status, marked_by_user_id, marked_at, created_at, updated_at)
SELECT id, @demo_second, @demo_yoga, 'CONFIRMED', NULL, NULL, @demo_now, @demo_now
FROM classes WHERE name = 'Yoga sau giờ làm' AND trainer_id = @demo_trainer
UNION ALL
SELECT id, @demo_member, @demo_combo, 'ATTENDED', @demo_trainer_user, ends_at,
    DATE_SUB(starts_at, INTERVAL 1 DAY), ends_at
FROM classes WHERE name = 'Yoga thư giãn' AND trainer_id = @demo_trainer;

INSERT INTO pt_sessions
    (trainer_id, room_id, member_id, membership_id, starts_at, ends_at, status,
     completed_by_user_id, completed_at, commission_amount, created_at, updated_at)
VALUES
    (@demo_trainer, @demo_pt_room, @demo_member, @demo_pt_pack,
        TIMESTAMP(DATE_SUB(CAST(@demo_today AS DATE), INTERVAL 6 DAY), '08:00:00'),
        TIMESTAMP(DATE_SUB(CAST(@demo_today AS DATE), INTERVAL 6 DAY), '09:00:00'), 'COMPLETED',
        @demo_trainer_user, TIMESTAMP(DATE_SUB(CAST(@demo_today AS DATE), INTERVAL 6 DAY), '09:00:00'), 60000,
        DATE_SUB(CAST(@demo_now AS DATETIME(6)), INTERVAL 7 DAY), DATE_SUB(CAST(@demo_now AS DATETIME(6)), INTERVAL 6 DAY)),
    (@demo_trainer, @demo_pt_room, @demo_member, @demo_pt_pack,
        TIMESTAMP(DATE_ADD(CAST(@demo_today AS DATE), INTERVAL 3 DAY), '08:00:00'),
        TIMESTAMP(DATE_ADD(CAST(@demo_today AS DATE), INTERVAL 3 DAY), '09:00:00'), 'CONFIRMED',
        NULL, NULL, NULL, @demo_now, @demo_now);

INSERT INTO checkins
    (member_id, membership_id, checked_by_user_id, checked_in_at, method, request_key,
     request_fingerprint, created_at, updated_at)
VALUES
    (@demo_member, @demo_combo, @demo_staff, TIMESTAMP(DATE_SUB(CAST(@demo_today AS DATE), INTERVAL 2 DAY), '10:00:00'),
        'MEMBER_CODE', UUID(), SHA2('demo-checkin-001', 256),
        TIMESTAMP(DATE_SUB(CAST(@demo_today AS DATE), INTERVAL 2 DAY), '10:00:00'), TIMESTAMP(DATE_SUB(CAST(@demo_today AS DATE), INTERVAL 2 DAY), '10:00:00')),
    (@demo_frozen, @demo_frozen_pack, @demo_staff, TIMESTAMP(DATE_SUB(CAST(@demo_today AS DATE), INTERVAL 4 DAY), '10:00:00'),
        'MEMBER_CODE', UUID(), SHA2('demo-checkin-002', 256),
        TIMESTAMP(DATE_SUB(CAST(@demo_today AS DATE), INTERVAL 4 DAY), '10:00:00'), TIMESTAMP(DATE_SUB(CAST(@demo_today AS DATE), INTERVAL 4 DAY), '10:00:00'));

INSERT INTO categories (code, name) VALUES
    ('SUPPLEMENTS', 'Thực phẩm bổ sung'), ('DRINKS', 'Nước uống'), ('ACCESSORIES', 'Phụ kiện tập luyện');
INSERT INTO suppliers (code, name, email) VALUES
    ('NCC-DEMO-001', 'Nhà cung cấp minh họa FitZone', 'warehouse@fitzone.example');
SET @demo_supplier = (SELECT id FROM suppliers WHERE code = 'NCC-DEMO-001');

INSERT INTO products (category_id, default_supplier_id, code, name, purchase_price, sale_price, reorder_level)
SELECT category.id, @demo_supplier, catalog.code, catalog.name, catalog.cost, catalog.price, catalog.threshold
FROM categories AS category
JOIN (
    SELECT 'SUPPLEMENTS' AS category_code, 'PROD-WHEY' AS code, 'Whey Protein vị vani' AS name,
        540000 AS cost, 720000 AS price, 5 AS threshold
    UNION ALL SELECT 'SUPPLEMENTS', 'PROD-BCAA', 'BCAA vị cam', 265000, 350000, 5
    UNION ALL SELECT 'DRINKS', 'PROD-WATER', 'Nước khoáng 500 ml', 5000, 12000, 7
    UNION ALL SELECT 'ACCESSORIES', 'PROD-TOWEL', 'Khăn tập cotton', 42000, 75000, 5
    UNION ALL SELECT 'ACCESSORIES', 'PROD-BAND', 'Dây kháng lực', 70000, 115000, 4
) AS catalog ON catalog.category_code = category.code;

INSERT INTO inventory_lots (product_id, supplier_id, lot_code, received_at, expires_on, unit_cost, quantity_available)
SELECT product.id, @demo_supplier, CONCAT(product.code, '-A'), DATE_SUB(CAST(@demo_now AS DATETIME(6)), INTERVAL 8 DAY),
    CASE WHEN product.code IN ('PROD-WHEY', 'PROD-BCAA', 'PROD-WATER') THEN DATE_ADD(CAST(@demo_today AS DATE), INTERVAL 3 MONTH) END,
    product.purchase_price, CASE WHEN product.code = 'PROD-WATER' THEN 6 ELSE 15 END
FROM products AS product WHERE product.code IN ('PROD-WHEY', 'PROD-BCAA', 'PROD-WATER', 'PROD-TOWEL', 'PROD-BAND');

INSERT INTO inventory_lots (product_id, supplier_id, lot_code, received_at, expires_on, unit_cost, quantity_available)
SELECT id, @demo_supplier, 'PROD-BCAA-EXPIRED', DATE_SUB(CAST(@demo_now AS DATETIME(6)), INTERVAL 6 MONTH),
    DATE_SUB(CAST(@demo_today AS DATE), INTERVAL 3 DAY), purchase_price, 3
FROM products WHERE code = 'PROD-BCAA';

INSERT INTO inventory_transactions (lot_id, recorded_by_user_id, type, quantity_delta, unit_cost, note, created_at, updated_at)
SELECT lots.id, @demo_staff, 'RECEIPT', lots.quantity_available + (lots.lot_code = 'PROD-WATER-A'),
    lots.unit_cost, 'Nhập kho minh họa', lots.received_at, lots.received_at
FROM inventory_lots AS lots WHERE lots.supplier_id = @demo_supplier;

INSERT INTO orders (member_id, created_by_user_id, order_no, status, created_at, updated_at)
VALUES (@demo_member, @demo_staff, 'POS-DEMO-001', 'COMPLETED',
    DATE_SUB(CAST(@demo_now AS DATETIME(6)), INTERVAL 1 DAY), DATE_SUB(CAST(@demo_now AS DATETIME(6)), INTERVAL 1 DAY));
SET @demo_pos = (SELECT id FROM orders WHERE order_no = 'POS-DEMO-001');

INSERT INTO order_details (order_id, product_id, product_name, unit_price, quantity, created_at, updated_at)
SELECT @demo_pos, id, name, sale_price, 1, DATE_SUB(CAST(@demo_now AS DATETIME(6)), INTERVAL 1 DAY), DATE_SUB(CAST(@demo_now AS DATETIME(6)), INTERVAL 1 DAY)
FROM products WHERE code = 'PROD-WATER';

INSERT INTO inventory_transactions
    (lot_id, order_detail_id, recorded_by_user_id, type, quantity_delta, unit_cost, created_at, updated_at)
SELECT lots.id, detail.id, @demo_staff, 'SALE', -detail.quantity, lots.unit_cost, detail.created_at, detail.created_at
FROM inventory_lots AS lots JOIN order_details AS detail ON detail.product_id = lots.product_id
WHERE detail.order_id = @demo_pos AND lots.lot_code = 'PROD-WATER-A';

INSERT INTO food_categories (code, name) VALUES
    ('MUSCLE', 'Tăng cơ'), ('WEIGHT-LOSS', 'Giảm cân'), ('HEALTHY', 'Healthy'), ('HIGH-PROTEIN', 'Giàu protein'),
    ('BREAKFAST', 'Bữa sáng'), ('LUNCH', 'Bữa trưa'), ('DINNER', 'Bữa tối'), ('BEVERAGE', 'Đồ uống');

INSERT INTO food_items (code, name, description, sale_price, calories, protein_g, carbs_g, fat_g, stock_quantity) VALUES
    ('FOOD-CHICKEN', 'Ức gà áp chảo', 'Ức gà áp chảo cùng rau củ theo mùa.', 89000, 390, 42, 15, 14, 14),
    ('FOOD-RICE', 'Cơm gạo lứt', 'Một phần cơm gạo lứt mềm, dùng kèm món chính.', 29000, 210, 5, 44, 2, 30),
    ('FOOD-SALAD', 'Salad ức gà', 'Xà lách, cà chua bi, ức gà và sốt chanh.', 85000, 315, 30, 18, 13, 12),
    ('FOOD-EGGS', 'Trứng luộc', 'Hai quả trứng luộc.', 24000, 155, 13, 1, 11, 18),
    ('FOOD-SALMON', 'Cá hồi nướng', 'Cá hồi nướng kèm salad và sốt chanh.', 129000, 470, 35, 26, 25, 8),
    ('FOOD-POTATO', 'Khoai lang hấp', 'Khoai lang hấp theo phần.', 25000, 170, 3, 39, 1, 20),
    ('FOOD-YOGURT', 'Sữa chua Hy Lạp', 'Sữa chua Hy Lạp nguyên vị kèm trái cây.', 55000, 220, 17, 27, 5, 13),
    ('FOOD-SMOOTHIE', 'Sinh tố chuối', 'Sinh tố chuối với sữa chua và một ít yến mạch.', 49000, 265, 11, 42, 7, NULL),
    ('FOOD-OATS', 'Overnight Oats', 'Yến mạch ngâm qua đêm cùng sữa và trái cây.', 65000, 338, 15, 49, 10, 11);

INSERT INTO food_item_categories (food_item_id, category_id)
SELECT foods.id, category.id FROM food_items AS foods
JOIN food_categories AS category ON
    (category.code = 'MUSCLE' AND foods.code IN ('FOOD-CHICKEN','FOOD-SALMON','FOOD-OATS'))
    OR (category.code = 'WEIGHT-LOSS' AND foods.code IN ('FOOD-SALAD','FOOD-POTATO'))
    OR (category.code = 'HEALTHY' AND foods.code IN ('FOOD-RICE','FOOD-SALAD','FOOD-POTATO','FOOD-YOGURT','FOOD-OATS'))
    OR (category.code = 'HIGH-PROTEIN' AND foods.code IN ('FOOD-CHICKEN','FOOD-EGGS','FOOD-SALMON','FOOD-YOGURT'))
    OR (category.code = 'BREAKFAST' AND foods.code IN ('FOOD-EGGS','FOOD-YOGURT','FOOD-OATS'))
    OR (category.code = 'LUNCH' AND foods.code IN ('FOOD-CHICKEN','FOOD-RICE','FOOD-SALAD','FOOD-SALMON'))
    OR (category.code = 'DINNER' AND foods.code IN ('FOOD-CHICKEN','FOOD-SALAD','FOOD-SALMON','FOOD-POTATO'))
    OR (category.code = 'BEVERAGE' AND foods.code = 'FOOD-SMOOTHIE');

INSERT INTO food_orders
    (member_id, created_by_user_id, order_no, pickup_at, status, status_changed_at, created_at, updated_at)
VALUES
    (@demo_member, @demo_member_user, 'FOOD-DEMO-001', TIMESTAMP(DATE_SUB(CAST(@demo_today AS DATE), INTERVAL 1 DAY), '05:00:00'),
        'COMPLETED', TIMESTAMP(DATE_SUB(CAST(@demo_today AS DATE), INTERVAL 1 DAY), '05:00:00'),
        TIMESTAMP(DATE_SUB(CAST(@demo_today AS DATE), INTERVAL 1 DAY), '03:00:00'), TIMESTAMP(DATE_SUB(CAST(@demo_today AS DATE), INTERVAL 1 DAY), '05:00:00')),
    (@demo_member, @demo_member_user, 'FOOD-DEMO-002', TIMESTAMP(DATE_ADD(CAST(@demo_today AS DATE), INTERVAL 1 DAY), '05:00:00'),
        'PENDING', @demo_now, @demo_now, @demo_now);

INSERT INTO food_order_details
    (food_order_id, food_item_id, food_name, unit_price, quantity, calories, protein_g, carbs_g, fat_g, created_at, updated_at)
SELECT orders.id, foods.id, foods.name, foods.sale_price, 1, foods.calories, foods.protein_g, foods.carbs_g,
    foods.fat_g, orders.created_at, orders.created_at
FROM food_orders AS orders
JOIN food_items AS foods ON
    (orders.order_no = 'FOOD-DEMO-001' AND foods.code IN ('FOOD-CHICKEN','FOOD-RICE'))
    OR (orders.order_no = 'FOOD-DEMO-002' AND foods.code IN ('FOOD-SALAD','FOOD-SMOOTHIE'));

INSERT INTO food_inventory_transactions
    (food_item_id, recorded_by_user_id, quantity_delta, type, note, created_at, updated_at)
SELECT id, @demo_staff, stock_quantity + (code IN ('FOOD-CHICKEN', 'FOOD-RICE')), 'RECEIPT',
    'Nhập nguyên phần minh họa', DATE_SUB(CAST(@demo_now AS DATETIME(6)), INTERVAL 2 DAY), DATE_SUB(CAST(@demo_now AS DATETIME(6)), INTERVAL 2 DAY)
FROM food_items WHERE stock_quantity IS NOT NULL AND code LIKE 'FOOD-%';

INSERT INTO food_inventory_transactions
    (food_item_id, food_order_detail_id, recorded_by_user_id, quantity_delta, type, created_at, updated_at)
SELECT detail.food_item_id, detail.id, @demo_staff, -detail.quantity, 'SALE',
    TIMESTAMP(DATE_SUB(CAST(@demo_today AS DATE), INTERVAL 1 DAY), '04:00:00'),
    TIMESTAMP(DATE_SUB(CAST(@demo_today AS DATE), INTERVAL 1 DAY), '04:00:00')
FROM food_order_details AS detail JOIN food_orders AS orders ON orders.id = detail.food_order_id
WHERE orders.order_no = 'FOOD-DEMO-001';

INSERT INTO invoices
    (invoice_no, membership_transaction_id, total_amount, revenue_category, status, issued_at, created_at, updated_at)
SELECT CONCAT('HĐ-DEMO-G-', event.id), event.id, plan.list_price,
    CASE WHEN plan.code = 'PT-8' THEN 'PT' ELSE 'MEMBERSHIP' END,
    CASE WHEN membership.status = 'PENDING_PAYMENT' THEN 'PARTIALLY_PAID' ELSE 'PAID' END,
    event.created_at, event.created_at, event.created_at
FROM membership_transactions AS event
JOIN member_memberships AS membership ON membership.id = event.membership_id
JOIN membership_plans AS plan ON plan.id = membership.plan_id
WHERE event.type = 'PURCHASE' AND membership.member_id IN (@demo_member, @demo_second, @demo_expired, @demo_frozen, @demo_debtor);

INSERT INTO invoices (invoice_no, order_id, total_amount, revenue_category, status, issued_at, created_at, updated_at)
SELECT 'HĐ-DEMO-POS-001', orders.id, SUM(detail.unit_price * detail.quantity), 'RETAIL', 'PAID',
    orders.created_at, orders.created_at, orders.created_at
FROM orders JOIN order_details AS detail ON detail.order_id = orders.id
WHERE orders.id = @demo_pos
GROUP BY orders.id, orders.created_at;

INSERT INTO invoices
    (invoice_no, food_order_id, total_amount, revenue_category, status, issued_at, created_at, updated_at)
SELECT CONCAT('HĐ-', orders.order_no), orders.id, SUM(detail.unit_price * detail.quantity), 'FOOD',
    CASE WHEN orders.status = 'COMPLETED' THEN 'PAID' ELSE 'OPEN' END,
    orders.created_at, orders.created_at, orders.updated_at
FROM food_orders AS orders JOIN food_order_details AS detail ON detail.food_order_id = orders.id
WHERE orders.order_no IN ('FOOD-DEMO-001', 'FOOD-DEMO-002')
GROUP BY orders.id, orders.order_no, orders.status, orders.created_at, orders.updated_at;

INSERT INTO payments
    (invoice_id, recorded_by_user_id, amount, method, status, confirmed_at,
     idempotency_key, request_fingerprint, created_at, updated_at)
SELECT invoice.id, @demo_staff, CASE WHEN invoice.status = 'PARTIALLY_PAID' THEN 300000 ELSE invoice.total_amount END,
    'CASH', 'CONFIRMED', CASE WHEN invoice.revenue_category = 'FOOD'
        THEN TIMESTAMP(DATE_SUB(CAST(@demo_today AS DATE), INTERVAL 1 DAY), '04:00:00') ELSE invoice.issued_at END,
    CONCAT('demo-pay-', invoice.id), SHA2(invoice.invoice_no, 256), invoice.issued_at, invoice.updated_at
FROM invoices AS invoice
WHERE invoice.invoice_no LIKE 'HĐ-DEMO-%' AND invoice.status IN ('PAID','PARTIALLY_PAID')
   OR invoice.invoice_no = 'HĐ-FOOD-DEMO-001';

INSERT INTO debts (invoice_id, due_on, status)
SELECT id, DATE_ADD(CAST(@demo_today AS DATE), INTERVAL 7 DAY), 'OPEN'
FROM invoices WHERE invoice_no LIKE 'HĐ-DEMO-G-%' AND status = 'PARTIALLY_PAID';

INSERT INTO equipment (room_id, code, name, equipment_type, purchased_on, purchase_price, status, next_maintenance_on) VALUES
    (@demo_group_room, 'EQ-DEMO-001', 'Máy chạy bộ T01', 'TREADMILL', DATE_SUB(CAST(@demo_today AS DATE), INTERVAL 2 YEAR),
        28500000, 'BROKEN', DATE_ADD(CAST(@demo_today AS DATE), INTERVAL 2 DAY)),
    (@demo_group_room, 'EQ-DEMO-002', 'Máy tập chân L02', 'LEG_PRESS', DATE_SUB(CAST(@demo_today AS DATE), INTERVAL 1 YEAR),
        19500000, 'AVAILABLE', DATE_ADD(CAST(@demo_today AS DATE), INTERVAL 4 DAY)),
    (@demo_yoga_room, 'EQ-DEMO-003', 'Bộ thảm Yoga', 'YOGA_MAT', DATE_SUB(CAST(@demo_today AS DATE), INTERVAL 1 YEAR),
        2900000, 'AVAILABLE', DATE_ADD(CAST(@demo_today AS DATE), INTERVAL 30 DAY));

INSERT INTO maintenance_records (equipment_id, created_by_user_id, type, status, scheduled_at, estimated_cost, description)
SELECT id, @demo_manager, 'REPAIR', 'SCHEDULED', TIMESTAMP(DATE_ADD(CAST(@demo_today AS DATE), INTERVAL 2 DAY), '04:00:00'),
    650000, 'Kiểm tra dây curoa và vệ sinh khoang động cơ'
FROM equipment WHERE code = 'EQ-DEMO-001';

INSERT INTO maintenance_records
    (equipment_id, created_by_user_id, completed_by_user_id, type, status, scheduled_at, finished_at,
     estimated_cost, actual_cost, description, result, next_maintenance_on, created_at, updated_at)
SELECT id, @demo_manager, @demo_manager, 'MAINTENANCE', 'COMPLETED', DATE_SUB(CAST(@demo_now AS DATETIME(6)), INTERVAL 30 DAY),
    DATE_SUB(CAST(@demo_now AS DATETIME(6)), INTERVAL 30 DAY), 300000, 270000, 'Vệ sinh, kiểm tra dây cáp và bôi trơn',
    'Thiết bị vận hành ổn định', next_maintenance_on, DATE_SUB(CAST(@demo_now AS DATETIME(6)), INTERVAL 33 DAY),
    DATE_SUB(CAST(@demo_now AS DATETIME(6)), INTERVAL 30 DAY)
FROM equipment WHERE code = 'EQ-DEMO-002';

INSERT INTO notifications (recipient_user_id, type, title, message, related_object_type, related_object_id, dedupe_key)
SELECT @demo_member_user, 'FOOD_ORDER_COMPLETED', 'Đơn đồ ăn đã hoàn thành', 'Đơn FOOD-DEMO-001 đã được nhận tại quầy.',
    'FOOD_ORDER', id, 'demo-food-order-completed-001'
FROM food_orders WHERE order_no = 'FOOD-DEMO-001';

INSERT INTO notifications (recipient_user_id, type, title, message, related_object_type, related_object_id, dedupe_key)
SELECT @demo_manager, 'LOW_STOCK', 'Nước khoáng sắp hết', 'Tồn khả dụng thấp hơn ngưỡng cảnh báo.',
    'PRODUCT', id, 'demo-low-stock-water'
FROM products WHERE code = 'PROD-WATER';

COMMIT;
