# Thiết kế cơ sở dữ liệu FITZONE

Hợp đồng thiết kế Giai đoạn 1. Xem [ERD](docs/ERD.md) và [hợp đồng REST API](API.md). Các tên bảng và cột dưới đây là đầu vào cho migration, entity và kiểm thử tích hợp.

## 1. Quy ước triển khai

- MySQL 8 dùng InnoDB, `utf8mb4`, khóa chính `BIGINT` tự tăng, tên bảng số nhiều và cột dạng `snake_case`. Mặc định cột bắt buộc có giá trị. Tài liệu dùng `?` cho cột có thể rỗng.
- Cột thời điểm dùng `DATETIME(6)` lưu UTC. Java truyền `Instant` hoặc đổi sang UTC tại biên lưu trữ. Ngày nghiệp vụ `DATE`, giờ mở cửa và khung sử dụng gói theo `Asia/Ho_Chi_Minh`. Báo cáo đổi mốc ngày địa phương sang khoảng UTC nửa mở trước khi truy vấn.
- Tiền VND dùng `DECIMAL(19,0)` và `BigDecimal`. Điểm số, cân nặng và các chất dinh dưỡng dùng `DECIMAL` với số chữ số thập phân theo đơn vị. Giá tiền trên API là chuỗi số nguyên.
- Hầu hết bảng có `created_at` và `updated_at` UTC. Bảng lịch sử chỉ ghi mới có hai mốc bằng nhau lúc tạo. Mã nghiệp vụ có `UNIQUE`. Email đăng nhập lưu giá trị chuẩn hóa, so sánh nhất quán với Spring Security. Chỉ mục được đặt tên rõ theo bảng và cột.
- Dùng `CHECK` cho tập trạng thái, số lượng dương, tồn kho không âm, khoảng thời gian hợp lệ và nguồn hóa đơn độc quyền. Quy tắc liên bảng nằm trong service Java có transaction và được kiểm tra lại khi đang giữ khóa.
- Flyway trong `backend/src/main/resources/db/migration/` là nguồn DDL. Hibernate chạy `ddl-auto=validate`. `database/schema.sql` là bản xuất để đọc và đối chiếu trong Workbench. Quy trình chạy mới chuẩn thực thi migration đúng một lần. `database/sample_data.sql` là dữ liệu minh họa nạp riêng vào môi trường demo, sau migration. Cách đồng bộ và nạp SQL được mô tả trong `database/README.md` ở giai đoạn triển khai.
- Tài khoản ứng dụng chỉ có quyền thao tác dữ liệu cần thiết. Tài khoản migration được cấp DDL trên database dự án. Mật khẩu băm BCrypt, mã đặt lại và định danh phiên băm trước khi lưu. Tệp SQL chỉ chứa dữ liệu minh họa và hash, không chứa bí mật triển khai.

## 2. Danh mục bảng

### Tài khoản, nhân viên và hội viên

| Bảng | Cột nghiệp vụ chính | Ràng buộc và truy vấn |
|---|---|---|
| `users` | `email, password_hash, display_name, status, token_version` | UQ email chuẩn hóa. Trạng thái ACTIVE, DISABLED. Kiểm tra hiệu lực tài khoản và phiên ở backend. |
| `roles` | `code, display_name` | UQ code thuộc ADMIN, MANAGER, STAFF, TRAINER, MEMBER. |
| `user_roles` | `user_id→users, role_id→roles` | PK ghép và chỉ mục `(role_id,user_id)`. |
| `staff_task_grants` | `user_id→users, capability, granted_by_user_id→users` | PK `(user_id,capability)`. Chỉ ADMIN thay đổi và chỉ cấp cho tài khoản STAFF. Kiểm tra quyền còn hiệu lực dựa cả trên vai trò hiện tại lẫn bản ghi cấp quyền. |
| `auth_sessions` | `user_id→users, jti_hash, expires_at, revoked_at?` | UQ jti_hash. Chỉ mục `(user_id,expires_at)`. Thu hồi khi đăng xuất và vô hiệu hóa phiên khi đổi mật khẩu. |
| `password_reset_tokens` | `user_id→users, request_id→password_reset_requests, token_hash, expires_at, used_at?` | UQ token_hash, request_id. Chỉ mục `(user_id,expires_at)`. Mã dùng một lần và có hạn. Chế độ demo do tầng ứng dụng kiểm soát. |
| `password_reset_requests` | `user_id→users, expires_at, handled_at?, handled_by_user_id?→users` | Chỉ mục `(user_id,created_at,id)`, `(handled_at,expires_at)`. Yêu cầu công khai trả thông báo đồng nhất. Yêu cầu hợp lệ đi vào hàng đợi nội bộ để người có quyền xử lý chế độ demo. |
| `employees` | `user_id→users, code, phone?, job_title?, hired_on, status` | UQ user_id, code. Quản lý hồ sơ nhân viên và trạng thái, quyền được tra từ user_roles. |
| `members` | `user_id?→users, code, full_name, birth_date?, gender?, phone?, email?, address?, joined_on, status, avatar_url?, note?` | UQ user_id, code. Chỉ mục `(status,joined_on)`, `(phone)`, `(full_name,id)`. Nhân viên tạo hồ sơ trước khi liên kết tài khoản được. |
| `member_account_link_codes` | `member_id→members, code_hash, email, expires_at, used_at?` | PK member_id, UQ code_hash. Mỗi hồ sơ có một mã hiện hành. Cấp lại làm mất hiệu lực mã cũ. Giao dịch liên kết khóa tài khoản và hai hồ sơ, giữ hồ sơ gốc và thu hồi phiên sau khi liên kết. |
| `health_records` | `member_id→members, recorded_by_user_id→users, measured_at, record_key, encrypted_payload, nonce, key_id` | UQ record_key sinh ở Java trước khi mã hóa. Chỉ mục `(member_id,measured_at,id)`. Chiều cao, cân nặng, tỷ lệ mỡ, cơ xương, ghi chú và tình trạng sức khỏe được mã hóa trước khi ghi. Kiểm tra dữ liệu ở Java trước mã hóa. |
| `trainer_assignments` | `trainer_id→trainers, member_id→members, starts_on, ends_on?` | Chỉ mục `(trainer_id,starts_on,ends_on)`, `(member_id,starts_on,ends_on)`. Điều kiện xem hội viên phụ trách được tính theo phân công đang hiệu lực. |

### Gói tập và kiểm soát vào cửa

| Bảng | Cột nghiệp vụ chính | Ràng buộc và truy vấn |
|---|---|---|
| `membership_plans` | `code, name, description?, duration_value, duration_unit, list_price, pt_session_limit?, is_active` | UQ code. Đơn vị DAY hoặc MONTH. Kỳ tháng cộng theo lịch. Giới hạn PT dương nếu gói có quyền PT. |
| `membership_plan_entitlements` | `plan_id→membership_plans, service_code` | PK ghép. Mã quyền GYM, PT và nhóm lớp YOGA, GROUP_GYM, ZUMBA, BOXING. |
| `membership_plan_access_hours` | `plan_id→membership_plans, weekday, opens_minute, closes_minute` | UQ `(plan_id,weekday,opens_minute)`. Khung giờ nửa mở, weekday ISO từ 1 đến 7, phút trong ngày từ 0 đến 1440. Chia cửa sổ qua nửa đêm thành hai đoạn theo ngày. |
| `member_memberships` | `member_id→members, plan_id→membership_plans, predecessor_id?→member_memberships, starts_on, ends_on_exclusive, status, session_limit?, plan_snapshot` | Chỉ mục `(member_id,status,starts_on,ends_on_exclusive)`, `(status,ends_on_exclusive)`. Snapshot quyền, tên, giá và khung giờ để thay đổi gói bán ra chỉ áp dụng cho đăng ký mới. |
| `membership_transactions` | `membership_id→member_memberships, related_membership_id?→member_memberships, actor_id→users, type, effective_on, reason?, event_payload` | Lịch sử ghi nối tiếp. Loại PURCHASE, RENEWAL, UPGRADE, FREEZE, UNFREEZE, TRANSFER, CANCEL. Chỉ mục `(membership_id,created_at,id)`, `(type,effective_on)`. |
| `membership_freezes` | `membership_id→member_memberships, starts_on, ends_on_exclusive, resumed_on?` | Chỉ mục `(membership_id,starts_on,ends_on_exclusive)`. Khung ngày không giao nhau trong cùng gói. Kết thúc sớm dựa trên resumed_on. |
| `checkin_credentials` | `member_id→members, token_hash, expires_at, used_at?` | UQ token_hash. Chỉ mục `(member_id,expires_at)`. Mã QR mô phỏng có hạn ngắn và chỉ dùng một lần. |
| `checkins` | `member_id→members, membership_id→member_memberships, checked_by_user_id→users, credential_id?→checkin_credentials, checked_in_at, method, request_key, request_fingerprint` | UQ `(checked_by_user_id,request_key)` và UQ credential_id. Phương thức MEMBER_CODE hoặc DEMO_QR. Chỉ mục `(member_id,checked_in_at)`, `(checked_in_at,id)`. Bảng lưu các lượt hợp lệ. |

### Huấn luyện viên, phòng, lịch và điểm danh

| Bảng | Cột nghiệp vụ chính | Ràng buộc và truy vấn |
|---|---|---|
| `trainers` | `user_id?→users, code, full_name, phone?, email?, specialties, years_experience, status` | UQ code, user_id. Specialties là mảng chuỗi JSON. Hiển thị lương và hoa hồng từ cấu hình đang hiệu lực. |
| `trainer_schedules` | `trainer_id→trainers, starts_at, ends_at, status` | Chỉ mục `(trainer_id,status,starts_at,ends_at)`. Lịch làm việc theo khoảng cụ thể, một ca bao trọn buổi tập. |
| `rooms` | `code, name, capacity, status` | UQ code. Capacity dương. |
| `classes` | `trainer_id→trainers, room_id→rooms, name, class_type, starts_at, ends_at, capacity, status` | Chỉ mục `(trainer_id,status,starts_at,ends_at)`, `(room_id,status,starts_at,ends_at)`, `(starts_at,status)`. Sức chứa lớp không vượt sức chứa phòng. |
| `class_bookings` | `class_id→classes, member_id→members, membership_id→member_memberships, status, marked_by_user_id?→users, marked_at?` | UQ `(class_id,member_id)`. Cho đăng ký lại bằng cập nhật bản ghi hủy nếu đủ điều kiện, lưu chuyển trạng thái trong audit. Chỉ mục `(class_id,status)`, `(member_id,status,class_id)`. |
| `pt_sessions` | `trainer_id→trainers, room_id?→rooms, member_id→members, membership_id→member_memberships, starts_at, ends_at, status, completed_by_user_id?→users, completed_at?, commission_amount?` | Chỉ mục theo `(trainer_id,status,starts_at,ends_at)`, `(room_id,status,starts_at,ends_at)`, `(member_id,status,starts_at,ends_at)`, `(membership_id,status)`. Lưu số tiền hoa hồng mô phỏng tại thời điểm hoàn thành. |

### Hàng hóa, giao dịch kho và thực đơn

| Bảng | Cột nghiệp vụ chính | Ràng buộc và truy vấn |
|---|---|---|
| `categories` | `code, name, is_active` | UQ code. Danh mục hàng bán lẻ. |
| `suppliers` | `code, name, phone?, email?, address?, is_active` | UQ code. |
| `products` | `category_id→categories, default_supplier_id?→suppliers, code, name, purchase_price, sale_price, reorder_level, status` | UQ code. Chỉ mục `(category_id,status,name)`. Tồn kho được theo dõi theo lô. |
| `inventory_lots` | `product_id→products, supplier_id?→suppliers, lot_code, received_at, expires_on?, unit_cost, quantity_available` | UQ `(product_id,lot_code)`. Chỉ mục `(product_id,expires_on,id)`. Bán và xuất hàng chọn lô khả dụng hết hạn sớm trước. Lô không hạn xếp sau lô có hạn. |
| `inventory_transactions` | `lot_id→inventory_lots, order_detail_id?→order_details, recorded_by_user_id→users, type, quantity_delta, unit_cost, note?` | Lịch sử nhập, xuất, điều chỉnh và bán, với SALE được tạo bởi service thanh toán. Chỉ mục `(lot_id,created_at,id)`. UQ `(order_detail_id,lot_id)` đối với lượt bán. |
| `orders` | `member_id?→members, created_by_user_id→users, order_no, status` | UQ order_no. Chỉ mục `(status,created_at,id)`. Hóa đơn giữ tổng phải thu. Có thể bán cho khách vãng lai. |
| `order_details` | `order_id→orders, product_id→products, product_name, unit_price, quantity` | UQ `(order_id,product_id)`. Lưu ảnh chụp tên và giá để hiển thị giao dịch cũ. |
| `food_categories` | `code, name, is_active` | UQ code. |
| `food_items` | `code, name, image_url?, description, sale_price, calories, protein_g, carbs_g, fat_g, status, stock_quantity?` | UQ code. Chỉ mục `(status,calories,id)`, `(name,id)`. Stock rỗng biểu thị món không theo dõi số lượng. Các giá trị dinh dưỡng là tham khảo. |
| `food_item_categories` | `food_item_id→food_items, category_id→food_categories` | PK ghép, chỉ mục `(category_id,food_item_id)`. Một món có nhiều nhóm như Giàu protein và Bữa trưa. |
| `food_orders` | `member_id→members, created_by_user_id→users, order_no, pickup_at, status, status_changed_at` | UQ order_no. Chỉ mục `(member_id,created_at,id)`, `(status,pickup_at,id)`. |
| `food_order_details` | `food_order_id→food_orders, food_item_id→food_items, food_name, unit_price, quantity, calories, protein_g, carbs_g, fat_g` | UQ `(food_order_id,food_item_id)`. Snapshot giá và dinh dưỡng theo mỗi phần. |
| `food_inventory_transactions` | `food_item_id→food_items, food_order_detail_id?→food_order_details, recorded_by_user_id→users, quantity_delta, type, note?` | UQ food_order_detail_id cho lượt bán. Chỉ mục `(food_item_id,created_at,id)`. Ghi cả điều chỉnh thủ công. |

### Hóa đơn, thanh toán và công nợ

| Bảng | Cột nghiệp vụ chính | Ràng buộc và truy vấn |
|---|---|---|
| `invoices` | `invoice_no, membership_transaction_id?→membership_transactions, order_id?→orders, food_order_id?→food_orders, total_amount, revenue_category, status, issued_at` | UQ invoice_no và từng FK nguồn. `CHECK` đúng một nguồn. Category MEMBERSHIP, PT, RETAIL hoặc FOOD. Trạng thái OPEN, PARTIALLY_PAID, PAID, VOID. |
| `payments` | `invoice_id→invoices, recorded_by_user_id→users, amount, method, status, confirmed_at?, idempotency_key, request_fingerprint, reference?` | UQ `(invoice_id,idempotency_key)` và chỉ mục unique V7 trên mã chuyển khoản đã xác nhận. Chỉ mục `(status,confirmed_at,id)`, `(invoice_id,status)`. Phương thức CASH hoặc BANK_TRANSFER, xác nhận bởi người dùng có quyền tại quầy. |
| `debts` | `invoice_id→invoices, due_on?, status` | UQ invoice_id. Phát sinh cho phần phải thu của gói tập. Số dư là tổng hóa đơn trừ các khoản đã xác nhận. Trạng thái OPEN, SETTLED hoặc VOID. |
| `trainer_compensation_settings` | `trainer_id→trainers, effective_from, monthly_base_salary, pt_commission_rate` | UQ `(trainer_id,effective_from)`. Hoa hồng phần trăm từ 0 đến 100. Lưu biểu giá hiệu lực theo thời gian để tổng hợp lương lịch sử. |

### Thiết bị, thông báo, nhật ký và cấu hình

| Bảng | Cột nghiệp vụ chính | Ràng buộc và truy vấn |
|---|---|---|
| `equipment` | `room_id?→rooms, code, name, equipment_type, purchased_on?, purchase_price?, status, next_maintenance_on?` | UQ code. Chỉ mục `(status,next_maintenance_on,id)`. Trạng thái AVAILABLE, BROKEN, IN_MAINTENANCE, RETIRED. |
| `maintenance_records` | `equipment_id→equipment, created_by_user_id→users, completed_by_user_id?→users, type, status, scheduled_at, finished_at?, estimated_cost?, actual_cost?, description, result?, next_maintenance_on?` | Chỉ mục `(equipment_id,scheduled_at,id)`, `(status,scheduled_at)`. Lưu cả lịch hẹn và kết quả sửa chữa, cập nhật thiết bị cùng transaction. |
| `notifications` | `recipient_user_id→users, type, title, message, related_object_type?, related_object_id?, dedupe_key, read_at?` | UQ `(recipient_user_id,dedupe_key)`. Chỉ mục `(recipient_user_id,read_at,created_at,id)`. Thông báo nội bộ theo sự kiện hoặc tác vụ định kỳ. |
| `audit_logs` | `actor_user_id?→users, action, object_type, object_id?, outcome, trace_id?, metadata?` | Chỉ mục `(object_type,object_id,created_at)`, `(actor_user_id,created_at)`. Trường metadata chỉ cho phép các thuộc tính nghiệp vụ đã định trước. |
| `gym_settings` | `setting_key, setting_value, updated_by_user_id→users` | UQ setting_key. Dùng cho cấu hình nghiệp vụ có kiểu ở service như tên CLB, múi giờ cố định và số ngày nhắc gia hạn. Bí mật kết nối và ký JWT dùng biến môi trường. |
| `club_opening_hours` | `weekday, opens_minute, closes_minute, updated_by_user_id→users` | UQ `(weekday,opens_minute)`. Khoảng phút nửa mở từ 0 đến 1440, weekday ISO từ 1 đến 7. Khoảng mở cùng ngày không giao nhau. Ngày không có khoảng mở là ngày đóng cửa. |

FK lịch sử, giao dịch đã phát sinh và quyền đang tham chiếu dùng `RESTRICT`. Chỉ cascade bảng nối của danh mục thực sự xóa được. Hồ sơ đã có lịch sử chuyển qua trạng thái ngừng hoạt động. Khi một bản ghi có thể xóa, khóa và kiểm tra tham chiếu trước thao tác, đồng thời ánh xạ lỗi FK thành lỗi nghiệp vụ. Dùng chỉ mục phục vụ tìm kiếm theo mã và tiền tố. Tra cứu chuỗi con trong dữ liệu demo có thể dùng truy vấn giới hạn và phân trang. Đánh giá `EXPLAIN` với dữ liệu lớn trước khi thêm full-text.

### Cấp quyền và mã hóa hồ sơ sức khỏe

Các cấp quyền STAFF gồm `CHECKIN_WRITE`, `INVENTORY_WRITE`, `POS_WRITE`, `FOOD_ORDERS_MANAGE`, `PAYMENTS_CONFIRM` và `HEALTH_RECORDS_WRITE`. Quản lý sửa hồ sơ nhân viên trong phạm vi STAFF/TRAINER. ADMIN thay đổi cấp quyền và ghi audit cùng transaction. Sau khi bị đổi vai trò hoặc cấp quyền, phiên tương ứng được thu hồi. Xóa grant khi bỏ vai trò STAFF để việc cấp lại vai trò không tự khôi phục các grant cũ.

Spring kiểm tra quyền và miền dữ liệu trước khi giải mã. Payload sức khỏe dùng AES-GCM qua Java Cryptography Architecture với nonce mới cho mỗi lần mã hóa. Dùng record_key và ID hội viên làm dữ liệu xác thực kèm theo. Lưu key_id để luân chuyển khóa. Khóa đặt qua cấu hình bí mật ngoài repo và database, tách khỏi khóa JWT. Số đo và ghi chú đã giải mã chỉ đi vào DTO được phép trả về, tránh log truy vấn chứa giá trị, audit plaintext hoặc index trên số đo. [OWASP Cryptographic Storage Cheat Sheet](https://cheatsheetseries.owasp.org/cheatsheets/Cryptographic_Storage_Cheat_Sheet.html#algorithms)

## 3. Quy tắc nghiệp vụ giao dịch

### Hiệu lực gói, chuyển nhượng và check-in

- Mua, gia hạn hoặc nâng cấp tạo gói chờ thanh toán, sự kiện và hóa đơn cùng transaction. Thanh toán đủ chuyển gói sang ACTIVE. Gói chờ thanh toán và gói chưa tới ngày bắt đầu không cấp quyền. Xác định hiệu lực từ trạng thái và khoảng `[starts_on, ends_on_exclusive)`. Trạng thái hiển thị EXPIRED có thể suy ra tại thời điểm đọc.
- Gia hạn giữ nguyên gói cũ và tạo gói nối tiếp, bắt đầu khi kỳ hiện tại kết thúc hoặc theo ngày bắt đầu hợp lệ nếu đã hết hạn. Nâng cấp tạo kỳ mới theo điều khoản ghi trên hóa đơn và đóng kỳ cũ ở thời điểm đủ tiền. Bản demo tính giá gói mới theo bảng giá, chính sách bù trừ có thể được bổ sung qua giao dịch riêng có đối soát.
- Bảo lưu ghi khoảng nghỉ riêng. Tính lại hạn gói một lần theo số ngày bảo lưu thực tế. Khi thay đổi quyền theo bảo lưu, nâng cấp hoặc chuyển nhượng, đối chiếu các buổi đã đặt bị ảnh hưởng. Từ chối thay đổi nếu còn lịch xác nhận không hợp lệ và yêu cầu người dùng xử lý lịch tương ứng.
- Chuyển nhượng tạo kỳ gói cho người nhận và đóng gói người gửi, giữ nguyên lịch sử gói và thanh toán của người gửi. Số buổi PT được chuyển bằng phần còn lại chưa dùng, sau khi giải quyết các lịch giữ chỗ đang tồn tại. Khóa hai hội viên theo ID tăng dần trước khi ghi.
- Check-in xác thực hội viên hoạt động, gói cấp quyền GYM, hạn gói, thời gian bảo lưu và giao của các cửa sổ theo gói với giờ mở cửa CLB tại thời điểm máy chủ. Gói không thiết lập khung giờ riêng dùng toàn bộ khung giờ CLB. Các khoảng mở 24 giờ kết thúc ở mốc 1440 trong DB. Với QR, chỉ nhận mã băm tra được, còn hạn, chưa dùng và gắn với đúng hội viên. Sau khi khóa hội viên và gói, khóa bản ghi credential và đối chiếu lại. Tra khóa idempotency trước khi thử tiêu thụ credential để yêu cầu lặp lại nhận kết quả trước đó khi fingerprint khớp. Ghi lượt hợp lệ và đặt used_at cùng transaction. Từ chối có mã nguyên nhân trong audit. Mã QR thô chỉ xuất hiện trong dữ liệu phát mã và yêu cầu check-in.

### Lịch, điểm danh và giới hạn PT

- Lịch dùng khoảng `[starts_at,ends_at)`. Hai lịch giao nhau khi `new_start < old_end AND new_end > old_start`. Kiểm tra cả lịch lớp và lịch PT đối với trainer và phòng. Kiểm tra booking lớp và PT đối với hội viên. Chỉ trạng thái chiếm lịch được tính. Lịch lùi giờ, sửa sức chứa hoặc xóa lớp đã phát sinh booking phải bảo toàn quyền của người đã đăng ký. Có thể yêu cầu hủy lịch xác nhận trước khi đổi khung giờ lớp.
- Đăng ký lớp khóa hội viên, tài nguyên lịch liên quan và lớp. Đọc lại ca dạy, quyền gói trong toàn bộ khoảng học và số booking đang chiếm chỗ. UQ `(class_id,member_id)` bảo vệ trùng.
- Đặt PT khóa hội viên, PT, phòng nếu có và gói đã chọn. Kiểm tra quyền gói cho toàn bộ khoảng tập. Giới hạn đặt mới bằng `session_limit - COMPLETED - CONFIRMED`. Hoàn thành chỉ chuyển một lần từ CONFIRMED sang COMPLETED và ghi người xác nhận, thời điểm, hoa hồng. Buổi hủy hoặc vắng giải phóng chỗ mà không trừ buổi đã sử dụng. Gói đồng bộ lịch qua khóa cùng một hội viên và cùng một gói.
- Điểm danh lớp cập nhật trạng thái ATTENDED hoặc NO_SHOW. Trainer chỉ ghi cho lịch mình phụ trách. Dữ liệu buổi tập là nguồn lịch sử hoạt động và đếm ca dạy.

### Thanh toán, kho và báo cáo

- Hóa đơn mô tả nghĩa vụ thu tiền. Lấy tổng phía Java từ giá thực tế và snapshot dòng hàng, chưa dùng số tiền tổng do trình duyệt gửi. Hóa đơn mua mới và gia hạn cho phép thanh toán từng phần và theo dõi công nợ. Hóa đơn nâng cấp thu đủ một lần để kiểm lại điều kiện sử dụng gói cũ trong giao dịch tất toán. POS và đồ ăn xác nhận một lần đủ tiền.
- Với hóa đơn gói hoặc PT, đọc ID nguồn rồi khóa hội viên và các gói liên quan theo ID tăng dần trước khi khóa hóa đơn. Với đơn POS hoặc đồ ăn, bắt đầu từ khóa hóa đơn. Sau đó đọc lại trạng thái và kiểm tra idempotency. Nếu khóa idempotency đã có và nội dung khớp, trả lại thanh toán đã ghi. Trạng thái và số dư của hóa đơn lấy theo dữ liệu hiện tại. Nếu nội dung khác, trả xung đột. Nếu thanh toán mới, kiểm tra khoản còn phải thu và trạng thái chứng từ trước khi ghi. Giao dịch không thành công rollback thanh toán, số lượng và cập nhật trạng thái.
- Đơn bán lẻ và đồ ăn dự kiến ở trạng thái PENDING trong khi chờ xác nhận. Khi thu đủ, POS trừ tồn lô rồi chuyển COMPLETED cùng transaction. Đồ ăn trừ tồn các món được quản lý số lượng rồi chuyển CONFIRMED trong cùng transaction với thanh toán. Nếu tồn thiếu, trả xung đột và giữ nguyên dữ liệu. Hai loại đơn cho phép hủy khi chưa thu tiền và đặt hóa đơn thành VOID. Xác nhận chuyển khoản yêu cầu mã tham chiếu để đối chiếu chứng từ tại quầy. Đồ ăn sau xác nhận tiến qua PREPARING, READY và COMPLETED.
- Hóa đơn, thanh toán xác nhận, nhật ký kho và thông báo trạng thái liên quan được ghi trong cùng transaction. Báo cáo doanh thu chỉ cộng `payments.amount` ở trạng thái CONFIRMED có `confirmed_at` trong khoảng lọc, nhóm theo `invoices.revenue_category`. Báo cáo dòng hàng bán chạy dùng chứng từ PAID và tổng số lượng theo dòng, tránh nối một-nhiều với thanh toán rồi cộng lặp.
- Chốt giả định Giai đoạn 1 cho phép demo xác nhận tiền mặt hoặc chuyển khoản do người có quyền kiểm tra tại quầy. Xử lý hoàn tiền tự động và đối soát cổng thanh toán nằm ngoài luồng mô phỏng này.

### Khóa và phục hồi

Áp dụng thứ tự khóa thống nhất trong các service có liên quan theo danh sách sau. Bắt đầu từ hội viên theo ID, trainer theo ID, phòng theo ID, gói hội viên, lịch/lớp, hóa đơn, đơn, hàng hóa theo ID, lô hàng theo ID và công nợ. Check-in khóa credential sau khi khóa hội viên và gói. Có thể đọc ID tài nguyên trước khi lấy khóa. Sau khi lấy đủ khóa đọc lại trạng thái và điều kiện để tránh dùng dữ liệu cũ. Dùng isolation READ COMMITTED và khóa ghi bi quan trên bản ghi tài nguyên tồn tại, vì việc chỉ khóa các booking đã có không ngăn tập kết quả rỗng bị chèn song song. Các luồng ghi cùng tài nguyên dùng chung thứ tự kể cả sửa lịch, hủy, hết hiệu lực, đổi trạng thái phòng và giao dịch quầy.

Ghi tất cả thay đổi liên quan trong một transaction. Nếu gặp deadlock hoặc thời gian chờ khóa, hủy transaction hiện tại trước khi retry giới hạn. Giữ khóa idempotency khi chạy lại thanh toán. Thêm bài test đồng thời trên MySQL cho giành chỗ cuối, trùng PT/lớp, hủy trong lúc điểm danh, cùng khóa thanh toán, và bán quá tồn.

## 4. Chỉ số và dữ liệu demo

- Hội viên hoạt động hiện tại dựa trên trạng thái hồ sơ và hiệu lực ít nhất một gói. Hội viên mới dựa trên `joined_on`. Hết hạn hoặc sắp hết hạn tính theo mốc kết thúc hiệu lực, dùng COUNT DISTINCT khi một hội viên có nhiều gói. Biểu đồ doanh thu dùng cùng một truy vấn nguồn thanh toán.
- Tỷ lệ gia hạn theo kỳ dùng số kỳ đủ điều kiện có kỳ nối tiếp loại RENEWAL đã thanh toán, chia số kỳ kết thúc trong khoảng. Lượt đặt và số buổi hoàn thành có chỉ số riêng. Lương cơ bản theo lịch sử cấu hình, hoa hồng theo các buổi PT hoàn thành trong kỳ.
- Dữ liệu demo cần ít nhất một tài khoản mỗi vai trò, hội viên đang hiệu lực/chờ thanh toán/hết hạn/bảo lưu, gói PT còn buổi, lớp gần đầy, lô hàng gần hết và hết hạn, món có theo dõi tồn, đơn ở nhiều trạng thái, hóa đơn trả một phần, thiết bị đến hạn bảo trì. Seed dùng dữ liệu hư cấu và thời gian tương đối để demo có thể lặp. Nạp dữ liệu gốc một lần sau Flyway vào schema demo rỗng. Tạo mẫu hồ sơ sức khỏe đi qua Java với khóa demo được cấu hình riêng để sinh ciphertext lúc chạy, tránh nhúng khóa hoặc chỉ số sức khỏe dạng thô vào SQL.
- Kiểm thử schema bằng migration trên database tách riêng. Chạy vòng quanh các bản ghi lịch sử để xác nhận UQ, FK, CHECK, rollback và nhật ký thanh toán. Kết quả thực thi được ghi tại `TEST_REPORT.md` khi có ứng dụng và MySQL 8.
