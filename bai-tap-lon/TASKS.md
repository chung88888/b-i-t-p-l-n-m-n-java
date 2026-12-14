# Nhiệm vụ FITZONE

Trạng thái `Chờ` chỉ nhiệm vụ chưa bắt đầu. Từng hạng mục phát triển gồm mã nguồn, kiểm thử và cập nhật hợp đồng liên quan.

| Mã | Trạng thái | Nhiệm vụ và chủ trì | Phụ thuộc | Kiểm chứng |
|---|---|---|---|---|
| A01 | Xong | Lead kiểm kê worktree, phiên bản và cổng | — | Repo trống tại `66f6ede`, đầu ra lệnh ghi trong hồ sơ. |
| A02 | Xong | Lead điều phối thiết kế DB, API và tiêu chí QA | A01 | Tài liệu có nhóm tệp sở hữu, các phụ thuộc và biên bản đối chiếu. |
| D01 | Xong | DB chốt schema, ERD và các index | A02 | Đối chiếu PK, FK, unique, index và luồng transaction trên thiết kế. |
| D02 | Xong | Lead và từng module chốt DTO, trạng thái HTTP và quyền | A02 | Rà soát tĩnh DTO, ví dụ thành công/lỗi và ma trận quyền. Kiểm thử ứng dụng theo từng module. |
| D03 | Xong | UI/UX dựng design system và các sơ đồ luồng | A02 | Có thành phần chia sẻ cho form, bảng, modal và trạng thái. |
| F01 | Xong | DevOps dựng Maven Wrapper, Vite, cấu hình env/MySQL | D01, D02 | Java 17, MySQL 8.4, migration/schema rỗng và ràng buộc DB, npm ci và boot smoke test. |
| F02 | Xong | Security thêm đăng ký, đăng nhập, phiên JWT và logout | F01 | MEMBER mặc định, 401/403 đúng, token hết hạn/thu hồi không dùng được. |
| F03 | Xong | Quản lý tài khoản, vai trò, quyền STAFF và thu hồi phiên | F02 | Kiểm giới hạn MANAGER, giữ ADMIN và thu hồi JWT. |
| F04 | Xong | Hồ sơ nhân viên, giờ mở cửa và ngưỡng nhắc hạn | F03 | Playwright kiểm hồ sơ, phân quyền và cập nhật cấu hình trên MySQL. |
| F05 | Xong | Liên kết tài khoản với hồ sơ CRM đã tạo tại quầy sau xác minh | F02, C01 | Mã có hạn và dùng một lần. Đăng nhập lại thấy gói và lịch sử của hồ sơ gốc. |
| C01 | Xong | Backend CRM, hồ sơ, tìm kiếm, InBody | F02 | CRUD/xóa có lịch sử, phân trang và cô lập dữ liệu nhạy cảm. |
| P00 | Xong | Backend lõi hóa đơn, thu từng phần, ghi nhận thanh toán đã xác nhận | F02 | Số dư, idempotency, chống vượt tổng hóa đơn và gọi xử lý nguồn hóa đơn cùng transaction khi tất toán. |
| C02 | Xong | Backend tạo gói, đăng ký, gia hạn | C01, P00 | Sau thanh toán, gói đúng ngày và lịch sử cũ còn đầy đủ. |
| C03 | Xong | Backend nâng cấp, bảo lưu, chuyển nhượng | C02 | Trạng thái/ngày đúng, sử dụng đồng thời không vượt quyền. |
| C04 | Xong | Backend PT, giờ làm, phòng và lịch lớp | F02 | Không chồng lịch PT/phòng, sức chứa hợp lệ. |
| C05 | Xong | Backend đặt/hủy, điểm danh, hoàn thành PT | C02, C04 | Đua ghế cuối, lượt cuối, lịch hội viên chồng nhau và lặp hoàn thành. |
| C06 | Xong | Backend check-in mã và QR | C03, F04 | 7 nhóm điều kiện hợp lệ/từ chối, lịch sử đúng. |
| M01 | Xong | Backend danh mục, nhà cung cấp, sản phẩm và kho | F02 | Tồn và lịch sử biến động khớp, không âm. |
| M02 | Xong | Backend POS và hóa đơn bán lẻ | M01, P00 | Chỉ kết toán hợp lệ mới trừ tồn và vào sổ. |
| M03 | Xong | Backend menu, ảnh, lọc, giỏ, dinh dưỡng | F02 | Lọc calorie, tổng macro theo số lượng và công bố tham khảo. |
| M04 | Xong | Backend đơn món, giờ nhận, hàng đợi và trạng thái | M03, P00 | Flow đầy đủ và rollback khi thiếu tồn. |
| P01 | Xong | Backend tra cứu hóa đơn, lịch sử và quản lý công nợ gói | P00 | Truy vấn đúng theo quyền, đối soát công nợ với từng lần thu. |
| P02 | Xong | Backend doanh thu, dashboard, thống kê và xuất Excel | P01, C05, M02, M04 | Khớp payment theo kỳ, tỷ lệ gia hạn, top món/SP và lương/hoa hồng. |
| E01 | Xong | Backend thiết bị và quản lý bảo trì | F02 | Sự cố → lịch → hoàn thành giữ lịch sử và chi phí. |
| N01 | Xong | Backend cảnh báo/hộp thư nội bộ | C03, C05, M01, M04, E01 | Nhắc hạn, sinh nhật, lịch, trạng thái món, kho và thiết bị không lặp. |
| U01 | Xong | Frontend shell, login và điều hướng 5 vai trò | D03, F02 | 403/404, form lỗi và navigation responsive. |
| U02 | Xong | Frontend CRM/gói, lịch, PT, check-in | U01, C01–C06 | Kiểm thao tác quản trị, PT và lịch hội viên qua API. |
| U03 | Xong | Frontend kho/POS/món, thanh toán, thiết bị, thông báo | U01, M01–M04, P01, E01, N01 | Form, giỏ, lịch sử, quyền và trạng thái mạng. |
| U04 | Xong | Frontend dashboard, báo cáo, biểu đồ và xuất | U01, P02 | Trạng thái loading/trống/lỗi, số liệu thật, responsive. |
| U05 | Xong | Frontend trang Nhân viên và Cài đặt | U01, F04 | Playwright kiểm quản lý hồ sơ, tài khoản, quyền và giờ CLB. |
| U06 | Xong | Giao diện Dashboard, tổng quan hội viên, đặt món và điều hướng responsive | U01, U03, U04 | Kiểm cùng MySQL và Chromium từ 320 đến 1440 px, thao tác bàn phím và vai trò. |
| I01 | Xong | Tích hợp các module đã triển khai qua Vite, Spring Boot và MySQL | U02–U04, U06 | Bảy luồng HTTP và Chromium đạt. Kiểm Flyway, cài SQL độc lập và đối soát số liệu. |
| Q01 | Xong | Hồi quy bảy luồng trên bản Giai đoạn 8 | I01, U05, F05 | HTTP, Chromium, Maven, Vitest, báo cáo kiểm thử và hạng mục bàn giao. |
| Q02 | Xong | QA hồi quy và rà soát độc lập Giai đoạn 8 | Q01 | Rà soát phân quyền, liên kết, lịch tuần, phân công và kết quả hồi quy. |
| R01 | Chờ | DevOps + Lead đóng gói, SQL, JAR, build frontend và báo cáo | Q02 | Thử cài sạch, hướng dẫn demo năm vai trò, ảnh thật, Word/PDF. |
