# Kế hoạch triển khai FITZONE GYM & YOGA

Xem [PROGRESS.md](PROGRESS.md) cho mốc hiện tại và bằng chứng. Các giai đoạn dưới đây là chín mốc của đề bài. Bốn nhóm lớn trong yêu cầu điều phối tương ứng với chuẩn bị (1–2), phát triển (3–6), tích hợp (7) và nghiệm thu (8–9).

| Giai đoạn | Công việc và đầu ra | Điều kiện chuyển mốc |
|---|---|---|
| 1. Phân tích | Kiểm kê Git/worktree, runtime, cổng và mã hiện có. Phân rã câu chuyện, soạn thiết kế cơ sở, phân vai, hồ sơ tiến độ/lỗi/kiểm thử. | Lead và QA đối chiếu thiết kế, ghi rõ phụ thuộc, công cụ thiếu và giới hạn. |
| 2. Thiết kế | Chốt đặc tả, ERD, endpoint và DTO cụ thể, kiểm quyền, vòng đời trạng thái. Chuẩn bị migration/SQL, luồng UX và tài liệu chuẩn. | DB/API/Backend dùng chung khóa, trạng thái, DTO và mã lỗi. Các thiết kế độc lập được duyệt trước khi các nhánh phụ thuộc triển khai. |
| 3. Khởi tạo | Spring Boot, Maven Wrapper, Java 17, Vite/React, cấu hình môi trường/MySQL, migration nền, đăng ký/đăng nhập/JWT/RBAC. | Chạy kết nối MySQL 8.4 thật, build hai đầu, đăng nhập 5 vai trò và kiểm quyền truy cập âm. |
| 4. Core | CRM, InBody, gói và lõi hóa đơn/kết toán cho gói, PT/phòng/lớp, đặt lịch, điểm danh và check-in. | Luồng 1–3 chạy trên schema kiểm thử, kiểm đua chỗ/lịch/quyền và giữ lịch sử. |
| 5. Mở rộng | Nhập/xuất kho, POS, menu, giỏ/đơn đồ ăn, dinh dưỡng, thanh toán/hóa đơn/công nợ, thiết bị/bảo trì, thông báo. | Luồng 4–7 chạy thật, thứ tự trạng thái, rollback, chống ghi nhận hai lần và đúng tồn kho. |
| 6. Giao diện | Dashboard số liệu thật, các trang quản trị/PT/hội viên, giỏ/checkout/theo dõi đơn, responsive, lỗi/trống/chờ, xuất báo cáo. | Kiểm tra form, routing, bàn phím, viewport desktop/tablet/mobile, đối chiếu biểu đồ với SQL. |
| 7. Tích hợp | Ghép từng nhánh vào `bai-tap-lon`, đồng bộ migrations, seed, config và hợp đồng. Chạy bảy luồng từ UI tới MySQL với vai trò thật. | Mỗi luồng có fixture xác định và bằng chứng thay đổi DB. Hợp đồng, báo cáo và phân quyền nhất quán. |
| 8. QA | QA độc lập chạy build, JUnit/Mockito, Spring Boot Test, API/MySQL và Playwright. Ghi lỗi, giao sửa, chạy lại, regression, Reviewer đối chiếu. | Bằng chứng đầy đủ, lỗi nghiêm trọng đã xử lý, Reviewer xác nhận dựa trên kết quả. |
| 9. Đóng gói | JAR, frontend build, SQL schema/sample, biến môi trường mẫu, hướng dẫn cài/chạy/demo và Word/PDF. | Cài sạch từ README, mở UI demo, kiểm tra artefact và tài liệu. |

## Phân luồng và checkpoint

- Thiết kế DB, API và ma trận QA có thể chạy cùng lúc sau khi Lead chốt các giả định chung. DB và API đối chiếu trạng thái, vai trò, mã định danh và các thao tác thay đổi nghiệp vụ trước khi bàn giao.
- Tại mốc khởi tạo, DB làm migration nền, Security làm xác thực, UI/UX lên hệ thống thị giác, DevOps cấu hình toolchain. Backend và frontend tích hợp đăng nhập khi schema và hợp đồng đã thống nhất.
- Thiết bị và danh mục hàng/món có thể phát triển cùng CRM. Booking/check-in cần quyền tập từ membership. Lõi hóa đơn/kết toán (P00) có trước khi triển khai gói có thanh toán hoặc kết toán kho/đơn; báo cáo doanh thu cần dữ liệu thanh toán thành công.
- Kiểm thử tự động đi cùng từng luồng. Sau mỗi hai hoặc ba nhiệm vụ trong một luồng, kiểm build và cách gọi qua điểm vào thật. Luồng liên module chỉ được nghiệm thu sau tích hợp. Reviewer làm việc sau vòng QA.
- Sau mỗi giai đoạn cập nhật [PROGRESS.md](PROGRESS.md) với phần hoàn thành, tệp đã tạo, chức năng đã quan sát, lỗi đang mở và công việc kế tiếp. Cập nhật [TASKS.md](TASKS.md), [BUGS.md](BUGS.md) và [TEST_REPORT.md](TEST_REPORT.md) khi có bằng chứng mới.

## Giả định và cách kiểm chứng

| Quyết định | Kiểm chứng hoặc điều kiện |
|---|---|
| Một cơ sở, có nhiều phòng, tiền VND, múi giờ Việt Nam | QR, lịch, hạn gói, doanh thu theo ngày được kiểm tra ở ranh giới 00:00 giờ địa phương. |
| Checkout tạo khoản phải thu. Kết toán qua xác nhận có phân quyền tại quầy. | Gói/PT hỗ trợ thanh toán từng phần và chỉ cấp quyền khi đủ tiền. POS/đồ ăn thanh toán đủ trong một lần. Kiểm retry, thiếu hàng, hủy và đối soát giao dịch đã xác nhận. |
| QR check-in, hoa hồng, thanh toán và khôi phục mật khẩu có cơ chế demo rõ ràng. | UI ghi đúng trạng thái mô phỏng, có audit, không tích hợp thiết bị hoặc dịch vụ bên ngoài khi chưa có cấu hình. |
| Tài liệu Word/PDF hoàn thiện khi có ảnh UI từ bản chạy thật. | Trang bìa để trống tên giảng viên, tên và mã sinh viên chưa cung cấp. |

## Hồ sơ bàn giao

- Source Java và React, Maven Wrapper, lockfile, JAR, bản build frontend, `.env.example`, `application-example.yml`, SQL schema và sample, cùng năm tài khoản demo theo vai trò.
- Báo cáo Word hoặc PDF có trang bìa, mục lục, giới thiệu, mục tiêu, đối tượng, lý do chọn đề tài, yêu cầu chức năng và phi chức năng, Use Case, ERD, database, kiến trúc, UI, API, mô tả chức năng, kiểm thử, kết quả, cài đặt, sử dụng, kết luận và hướng phát triển.
- Hình minh họa là ảnh chụp dashboard, check-in, lịch và đặt món từ bản chạy. Hướng dẫn bảo vệ gồm kịch bản trình diễn và các điểm cần giải thích về Java, transaction, RBAC, SQL và cách xác nhận số liệu.
