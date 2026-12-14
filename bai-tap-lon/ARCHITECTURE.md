# Kiến trúc FITZONE GYM & YOGA

## Bố cục

FITZONE là ứng dụng monorepo cho một cơ sở tập. Trình duyệt chạy React TypeScript, Vite, Tailwind CSS, React Router, Axios, Recharts và Lucide React. Backend Java 17 dùng Spring Boot 3.5.x, Spring Web, Bean Validation, Spring Security, Spring Data JPA và Hibernate. Maven Wrapper đóng đinh Maven. MySQL 8.4/InnoDB lưu dữ liệu. Dev dùng cổng frontend 5173, API 8080, MySQL 3306. Phiên bản vá của compiler, thư viện và công cụ build được ghi cố định khi khởi tạo. [Yêu cầu Spring Boot 3.5](https://docs.spring.io/spring-boot/3.5/system-requirements.html), [hướng dẫn Vite](https://vite.dev/guide/).

```mermaid
flowchart LR
  A["Nhân viên, quản lý, PT, quản trị"] --> UI["React: giao diện vận hành"]
  M["Hội viên"] --> MP["React: cổng hội viên"]
  MP --> API["Spring Security + REST /api/v1"]
  UI --> API
  API --> B["Controller → Service nghiệp vụ"]
  B --> D["Repository/JPA"]
  T["Lịch tác vụ thông báo"] --> B
  D --> DB[("MySQL 8.4")]
```

| Thư mục | Trách nhiệm |
|---|---|
| `backend/src/main/java/com/gymmanagement/<module>/` | Bên trong mỗi module có controller, dto, service, repository, entity và mapper khi cần. |
| `backend/src/main/java/com/gymmanagement/{config,security,common}/` | Khởi tạo app, xác thực/ủy quyền, cấu hình, ngoại lệ và DTO dùng chung. |
| `backend/src/main/resources/` | Cấu hình Spring và migration Flyway. Hibernate dùng `ddl-auto: validate`. |
| `frontend/src/{layouts,routes,components,contexts,services,styles}/` | Khung điều hướng, UI dùng chung, quyền hiển thị, client Axios. |
| `frontend/src/pages/{admin,trainer,member,auth}/` | Trang theo nhóm sử dụng. Các nhóm quyền bổ sung dùng chung layout quản trị. |
| `database/`, `docs/` | Bản SQL bàn giao, tài liệu và báo cáo môn học. |

## Ranh giới nghiệp vụ

| Module Java | Hợp đồng với module khác |
|---|---|
| `identity` | Trả định danh và quyền hiệu lực, quản lý tài khoản nhân viên và vai trò. Đăng ký thành viên gọi dịch vụ tạo hồ sơ trong cùng transaction. |
| `members` | Hồ sơ, InBody và lịch sử. Truy xuất tab lịch sử qua dịch vụ đọc của module sở hữu. |
| `membership` | Cấp quyền sử dụng, kỳ tập, giao dịch gia hạn/nâng cấp/bảo lưu/chuyển nhượng. Sử dụng kết toán để kích hoạt đúng một lần. |
| `booking` | PT, phòng, lịch làm việc, lịch lớp, đặt chỗ, điểm danh. Dùng quyền sử dụng và khóa chung cho lịch chồng lấn. |
| `access` | Kiểm quyền vào cổng từ gói và thời gian địa phương, ghi nhận lượt check-in được duyệt. |
| `commerce` | Sản phẩm, nhà cung cấp, nhập/xuất, POS và đồ ăn. Giữ snapshot đơn giá/dinh dưỡng. |
| `finance` | Hóa đơn, công nợ, thanh toán và sổ doanh thu. Điều phối kết toán qua các thao tác nghiệp vụ nội bộ cùng transaction. |
| `equipment` | Trạng thái thiết bị, bảo trì, sửa chữa và nhật ký chi phí. |
| `notifications`, `reporting` | Gửi thông báo nội bộ theo sự kiện và lịch. Báo cáo dùng truy vấn đọc tổng hợp trên dữ liệu thật. |

Tên Java dùng PascalCase cho kiểu, camelCase cho biến/phương thức, API dùng camelCase và SQL dùng snake_case. Service gửi DTO qua HTTP, dùng `Instant` cho dấu thời gian và `LocalDate` cho ngày nghiệp vụ. Báo cáo quy đổi ngày theo `Asia/Ho_Chi_Minh` và lọc timestamp theo khoảng nửa mở. Java dùng `BigDecimal` cho tiền VND và dinh dưỡng. Request ID dùng xuyên suốt lỗi và log. Quy ước HTTP cùng danh mục tài nguyên nằm trong [API.md](API.md).

## Quyết định tích hợp và dữ liệu

- Admin có quyền toàn hệ thống. Các vai trò còn lại theo quyền tác vụ và phạm vi bản ghi. Quản trị viên cấp quyền tác vụ bổ sung cho từng STAFF. Route guard giúp điều hướng, Spring kiểm quyền cho từng hành động và từng bản ghi. Phiên JWT hết hạn ngắn, có phiên phía máy chủ để thu hồi. BCrypt dùng cho mật khẩu, dữ liệu InBody và ghi chú sức khỏe nhạy cảm được mã hóa bằng khóa nằm ngoài repo. Khôi phục demo qua quy trình nội bộ, kênh email chỉ có khi được cấu hình.
- Thanh toán mặc định tại quầy, do vai trò được cấp quyền xác nhận. Giữ chỗ, giữ lượt PT, tồn kho và kết toán phải qua transaction MySQL. Các thao tác kiểm tra rồi ghi dùng khóa hàng ổn định và ràng buộc duy nhất. Quy tắc ghi nhận và đối soát ở [DATABASE.md](DATABASE.md).
- Đề xuất mô phỏng QR bằng mã dùng một lần, TTL ngắn và chủ tài khoản xác định. Khung giờ mở cửa và mốc nhắc hạn do quản trị viên cập nhật có audit. Lead giữ hợp đồng cài đặt, backend sở hữu package `settings`, check-in và thông báo đọc qua dịch vụ công khai của package.
- Docker tùy chọn. Tách cấu hình dev/test/demo, tài khoản DB kiểm thử dùng schema riêng. Cấu hình bí mật từ môi trường. Demo đọc dữ liệu mẫu và bí mật khởi tạo do người chạy cung cấp.

## Hướng giao diện

Navy cho điều hướng, nền sáng cho dữ liệu, xanh cho hành động chính, cam cho điểm nhấn. Dashboard có tổng số, biểu đồ theo khoảng ngày, công việc cần xử lý và truy cập nhanh. Desktop dùng sidebar cố định, tablet và mobile dùng drawer điều hướng, bảng có vùng cuộn riêng. Lịch tuần có bảng lịch gọn cho màn hình nhỏ. Thực đơn dùng ảnh có nguồn được phép, bộ lọc và giỏ có tổng dinh dưỡng. Mọi trang có nhãn biểu mẫu, điều hướng bàn phím, trạng thái chờ/trống/lỗi và phản hồi thao tác. Nội dung bài nộp dùng ảnh chụp từ ứng dụng đang chạy.

| Thành phần | Đặc tả ban đầu |
|---|---|
| Màu và chữ | Sidebar `#111B31`, nền `#F4F7FB`, bề mặt `#FFFFFF`, chữ chính `#111827`, nút chính `#1D4ED8`, nhấn cam `#C2410C`. Dùng Inter có bộ ký tự tiếng Việt, với font hệ thống dự phòng. Trạng thái có nhãn chữ và icon cùng màu. |
| Điều hướng | Quản trị chia nhóm Tổng quan, Hội viên, Lịch & ra vào, Bán hàng, Vận hành và Cài đặt. PT vào lịch được phân công và danh sách hội viên phụ trách. Cổng hội viên ưu tiên gói hiện tại, lịch sắp tới, thực đơn và đơn. |
| Luồng thao tác | Dùng bảng và bộ lọc cho CRM, danh mục và giao dịch. Form tạo/sửa có lỗi cạnh trường. Hộp thoại xác nhận các thao tác xóa/hủy. Quầy dùng trạng thái rõ cho một hóa đơn trước và sau xác nhận. |
| Thực đơn | Card ảnh, tên, giá, calories, protein và nút thêm. Desktop hiển thị tổng giỏ cạnh danh sách khi có chỗ. Mobile dẫn vào giỏ từ nút nổi có nhãn và tổng số món. |
| Điểm kiểm tra UI | Kiểm ở 1440, 1024, 768 và 390 px, tab/focus bàn phím, lỗi từ API, responsive bảng và lịch. Biểu đồ có nhãn dữ liệu và hiển thị trạng thái khi kỳ lọc trống. |
