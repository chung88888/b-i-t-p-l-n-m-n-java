ALTER TABLE membership_plans ADD name VARCHAR(160);
ALTER TABLE member_memberships ADD plan_snapshot VARCHAR(2000);
ALTER TABLE member_memberships ADD session_limit INT;
CREATE TABLE membership_freezes (
    membership_id BIGINT REFERENCES member_memberships(id),
    starts_on DATE, ends_on_exclusive DATE, resumed_on DATE
);
CREATE TABLE rooms (id BIGINT PRIMARY KEY, name VARCHAR(160));
CREATE TABLE classes (
    id BIGINT PRIMARY KEY, trainer_id BIGINT REFERENCES trainers(id), room_id BIGINT REFERENCES rooms(id),
    name VARCHAR(160), starts_at TIMESTAMP(6), status VARCHAR(20)
);
CREATE TABLE class_bookings (
    id BIGINT PRIMARY KEY, class_id BIGINT REFERENCES classes(id), member_id BIGINT REFERENCES members(id), status VARCHAR(20)
);
CREATE TABLE pt_sessions (
    id BIGINT PRIMARY KEY, trainer_id BIGINT REFERENCES trainers(id), room_id BIGINT REFERENCES rooms(id),
    member_id BIGINT REFERENCES members(id), membership_id BIGINT REFERENCES member_memberships(id),
    starts_at TIMESTAMP(6), status VARCHAR(20)
);
ALTER TABLE trainers ADD full_name VARCHAR(180);
ALTER TABLE notifications ADD read_at TIMESTAMP(6);

INSERT INTO users(id,email,password_hash,display_name,status) VALUES
  (41,'owner@example.test','unused','Hội viên chính','ACTIVE'),
  (42,'other@example.test','unused','Hội viên khác','ACTIVE');
INSERT INTO members(id,user_id,code,full_name,joined_on,status) VALUES
  (201,41,'OWNER','Hội viên chính','2026-01-01','ACTIVE'),
  (202,42,'OTHER','Hội viên khác','2026-01-01','ACTIVE');
INSERT INTO membership_plans(id,name) VALUES (401,'Gói đã đổi tên'),(402,'Gói Yoga');
INSERT INTO member_memberships
    (id,member_id,plan_id,status,starts_on,ends_on_exclusive,plan_snapshot,session_limit) VALUES
  (301,201,401,'ACTIVE','2026-12-01','2027-01-01','{"name":"Gói PT đã mua"}',5),
  (302,201,402,'ACTIVE','2026-12-02','2027-01-02','{"name":"Yoga linh hoạt"}',NULL),
  (303,202,401,'PENDING_PAYMENT','2026-12-01','2027-01-01','{"name":"Gói riêng"}',5);
INSERT INTO membership_freezes VALUES (302,'2026-12-02','2026-12-04',NULL);
INSERT INTO rooms VALUES (500,'Phòng Yoga');
INSERT INTO trainers(id,full_name) VALUES (501,'PT An');
INSERT INTO classes VALUES (601,501,500,'Yoga buổi tối','2026-12-04 08:00:00','SCHEDULED');
INSERT INTO class_bookings VALUES (602,601,201,'CONFIRMED'),(603,601,202,'CONFIRMED');
INSERT INTO pt_sessions VALUES
  (610,501,NULL,201,301,'2026-12-01 08:00:00','COMPLETED'),
  (611,501,NULL,201,301,'2026-12-04 07:00:00','CONFIRMED');
INSERT INTO checkins (member_id,membership_id,checked_by_user_id,checked_in_at,method,request_key,request_fingerprint) VALUES
  (201,301,41,'2026-11-30 16:59:59','MEMBER_CODE','NOVEMBER','hash-1'),
  (201,301,41,'2026-11-30 17:00:00','MEMBER_CODE','DECEMBER','hash-2'),
  (202,303,42,'2026-12-02 12:00:00','MEMBER_CODE','OTHER','hash-3');
INSERT INTO notifications(recipient_user_id,read_at) VALUES (41,NULL),(41,'2026-12-02 00:00:00'),(42,NULL);
INSERT INTO food_orders(id,member_id,created_by_user_id,order_no,pickup_at,status,status_changed_at) VALUES
  (701,201,41,'MON-201','2026-12-04 09:00:00','PENDING','2026-12-03 00:00:00'),
  (702,202,42,'MON-202','2026-12-04 09:00:00','PENDING','2026-12-03 00:00:00');
INSERT INTO membership_transactions(id,membership_id,type) VALUES (801,301,'PURCHASE'),(802,303,'PURCHASE');
INSERT INTO invoices(id,membership_transaction_id,food_order_id,total_amount,revenue_category,status) VALUES
  (901,801,NULL,300000,'PT','PARTIALLY_PAID'),(902,NULL,701,62000,'FOOD','OPEN'),
  (903,NULL,702,62000,'FOOD','OPEN'),(904,802,NULL,900000,'MEMBERSHIP','OPEN');
INSERT INTO payments (invoice_id,amount,status) VALUES
  (901,100000,'CONFIRMED'),(901,50000,'FAILED');
