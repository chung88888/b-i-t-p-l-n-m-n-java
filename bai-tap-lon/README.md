# FITZONE GYM & YOGA

Hệ thống quản lý phòng tập bằng Java 17, Spring Boot, React và MySQL 8.4. Bản hiện tại có xác thực theo vai trò, CRM và InBody, vòng đời gói tập, thanh toán tại quầy, check-in, lịch lớp và PT, kho/POS, đặt món, thiết bị và báo cáo Excel. Tiến độ các module nghiệp vụ theo [TASKS.md](TASKS.md).

## Yêu cầu

- JDK 17. Kiểm tra bằng `java -version` và `javac -version`.
- Node.js 22 LTS từ 22.12 và npm. Kiểm tra bằng `node --version` và `npm --version`.
- MySQL 8.4. MySQL Workbench, Docker và Maven cài toàn cục là tùy chọn. Maven Wrapper trong `backend/` tải Maven 3.9.11 ở lần chạy đầu.

## Chạy tại máy cá nhân

1. Tạo schema rỗng và tài khoản MySQL có quyền trên schema dự án. Xem [lệnh tạo schema và tài khoản](database/README.md#khởi-tạo-bằng-flyway).
2. Từ thư mục gốc, sao chép `.env.example` thành `.env`. Cập nhật `DB_URL`, `DB_USER`, `DB_PASSWORD`, `JWT_SECRET` và `HEALTH_ENCRYPTION_KEY`. Chạy `openssl rand -base64 32` hai lần để tạo hai khóa riêng cho JWT và InBody. Giữ lại khóa InBody để đọc hồ sơ đã ghi. Backend đọc `.env` hoặc biến môi trường. Xem [cấu hình mẫu Spring](backend/application-example.yml).
3. Chạy backend. Flyway tạo cấu trúc và danh mục vai trò trên MySQL khi khởi động.

   ```sh
   cd backend
   ./mvnw spring-boot:run
   ```

   Kiểm tra tại `http://127.0.0.1:8080/api/v1/health`. Khi kết nối MySQL hợp lệ, API trả `{"data":{"status":"UP"}}`.

4. Để dùng các tài khoản và dữ liệu trình diễn, chạy [lệnh nạp dữ liệu mẫu](database/README.md#nạp-dữ-liệu-trình-diễn) một lần sau khi Flyway hoàn thành. Bảng tại đó liệt kê email và mật khẩu demo.
5. Mở terminal khác, đi tới thư mục gốc dự án và khởi chạy frontend.

   ```sh
   cd frontend
   npm ci
   npm run dev
   ```

   Mở `http://127.0.0.1:5173`. Nếu backend dùng địa chỉ khác, cấu hình `API_PROXY_TARGET` theo [mẫu frontend](frontend/.env.example). Khi triển khai bản tĩnh, cấu hình máy chủ web chuyển `/api` tới Spring Boot và các route giao diện tới `index.html`.

Xem [hướng dẫn sử dụng](docs/USER_GUIDE.md) để trình diễn hồ sơ, gói tập, check-in, Yoga/PT, bán hàng, đặt món, bảo trì và báo cáo.

## Kiểm thử và build

| Thành phần | Chạy ở thư mục | Lệnh | Đầu ra |
|---|---|---|---|
| Backend | `backend/` | `./mvnw clean verify` | `target/fitzone-backend-0.1.0-SNAPSHOT.jar` |
| Frontend | `frontend/` | `npm test`, `npm run build` | `dist/` |

Sau khi cấu hình .env và MySQL, chạy JAR từ `backend/` bằng `java -jar target/fitzone-backend-0.1.0-SNAPSHOT.jar`. Trên Windows dùng `mvnw.cmd` thay cho `./mvnw`.

## Tài liệu dự án

- [Tiến độ](PROGRESS.md) · [Kế hoạch chín giai đoạn](PLAN.md) · [Nhiệm vụ](TASKS.md) · [Phân công](docs/agents/README.md)
- [Yêu cầu](docs/REQUIREMENTS.md) · [Kiến trúc](ARCHITECTURE.md) · [Database](DATABASE.md) · [ERD](docs/ERD.md)
- [REST API](API.md) · [DTO](docs/DTO.md) · [Thiết kế giao diện](docs/UI_DESIGN.md)
- [Cài đặt](docs/INSTALLATION.md) · [Hướng dẫn sử dụng](docs/USER_GUIDE.md) · [Báo cáo kiểm thử](TEST_REPORT.md) · [Sổ lỗi](BUGS.md)
