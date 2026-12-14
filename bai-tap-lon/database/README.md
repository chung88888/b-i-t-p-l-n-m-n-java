# Cơ sở dữ liệu FITZONE

MySQL 8.4 dùng InnoDB và `utf8mb4`. Xem [thiết kế dữ liệu](../DATABASE.md), [ERD](../docs/ERD.md) và [cấu hình backend](../backend/application-example.yml).

## Khởi tạo bằng Flyway

Tạo một schema riêng cho dự án trong MySQL Workbench hoặc client MySQL. Dùng tài khoản MySQL được phép quản lý schema để chạy lệnh sau.

```sql
CREATE DATABASE fitzone_demo CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
CREATE USER 'fitzone_demo'@'127.0.0.1' IDENTIFIED BY '<mật khẩu cục bộ do bạn đặt>';
GRANT SELECT, INSERT, UPDATE, DELETE, CREATE, ALTER, INDEX, REFERENCES
ON fitzone_demo.* TO 'fitzone_demo'@'127.0.0.1';
```

Cấu hình `DB_URL`, `DB_USER` và `DB_PASSWORD` trong môi trường backend. Ví dụ URL JDBC là `jdbc:mysql://127.0.0.1:3306/fitzone_demo?connectionTimeZone=UTC&forceConnectionTimeZoneToSession=true`. Kết nối MySQL phải dùng UTC cho các cột thời điểm và giá trị mặc định do database tạo. Sau đó khởi chạy backend.

```bash
cd backend
./mvnw spring-boot:run
```

Flyway áp dụng các migration V1–V8 và ghi lịch sử trong `flyway_schema_history`. Hibernate đối chiếu các entity đã được triển khai với schema. V1 tạo danh mục năm vai trò, V2 tạo gói và check-in, V3 tạo lịch, V4 tạo kho và đơn, V5 tạo chứng từ tài chính, V6 tạo thiết bị và cấu hình. V7 chống ghi trùng mã chuyển khoản đã xác nhận. V8 tạo bảng mã liên kết hồ sơ hội viên. Quyền DDL trong ví dụ phục vụ việc khởi chạy Flyway trên máy cá nhân. Khi tách tài khoản triển khai, cấp DML tối thiểu cho tài khoản mà ứng dụng sử dụng thường xuyên.

## Nạp dữ liệu trình diễn

Sau khi Flyway khởi tạo một schema demo mới, chạy script từ thư mục gốc dự án. Lệnh `--password` yêu cầu nhập mật khẩu MySQL qua dấu nhắc.

```bash
mysql --host=127.0.0.1 --port=3306 --user=fitzone_demo --password --default-character-set=utf8mb4 fitzone_demo < database/sample_data.sql
```

Trong Workbench, chọn `fitzone_demo` làm schema mặc định, mở script và chạy toàn bộ bằng một kết nối. Script dùng transaction và nạp một lần trên schema demo mới. Dữ liệu gồm vai trò, hội viên, gói, lớp, buổi PT, lượt check-in, thực đơn, kho, đơn, thanh toán và thiết bị với ngày tương đối so với lúc nạp. Có thể dùng mã `FIT-DEMO-001` để trình diễn check-in trong giờ mở cửa. Mẫu hồ sơ sức khỏe được thêm qua API khi module tương ứng chạy với khóa mã hóa đã cấu hình.

| Vai trò | Email |
|---|---|
| ADMIN | `admin@fitzone.example` |
| MANAGER | `manager@fitzone.example` |
| STAFF | `staff@fitzone.example` |
| TRAINER | `trainer@fitzone.example` |
| MEMBER | `member@fitzone.example` |

Các tài khoản hư cấu trên dùng mật khẩu công khai dành riêng cho demo cục bộ `FitZoneDemo!2026`. SQL lưu hash BCrypt. Migration thông thường chỉ tạo vai trò. Tạo tài khoản triển khai bằng quy trình quản trị và bí mật riêng.

## Mở bản SQL trong Workbench

`schema.sql` là nội dung Flyway V1–V8 theo thứ tự chạy kèm thiết lập phiên UTC và bộ ký tự. Có thể nhập bản này vào một schema rỗng dành riêng cho đọc cấu trúc, dựng mô hình ER hoặc chạy thử câu lệnh SQL. Có thể nạp tiếp `sample_data.sql` để xem quan hệ và báo cáo minh họa. Luồng chạy Spring Boot dùng schema rỗng do Flyway tự quản lý. Khi thêm migration, đồng bộ bản chụp `schema.sql` theo thứ tự phiên bản.

Kiểm tra nhanh trong schema đã nạp dữ liệu mẫu.

```sql
SELECT VERSION();
SELECT code FROM roles ORDER BY code;
SELECT COUNT(*) AS sample_members FROM members WHERE code LIKE 'FIT-DEMO-%';
SELECT i.revenue_category, SUM(p.amount) AS confirmed_revenue
FROM payments AS p
JOIN invoices AS i ON i.id = p.invoice_id
WHERE p.status = 'CONFIRMED'
GROUP BY i.revenue_category
ORDER BY i.revenue_category;
```
