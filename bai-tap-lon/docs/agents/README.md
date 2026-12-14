# Phân công agent và bàn giao

Các vai trò dưới đây gộp danh sách theo nghiệp vụ và danh sách theo chuyên môn của đề bài. Một agent có thể đảm nhiệm nhiều vai trò ở các đợt khác nhau. Mỗi đợt có tối đa bốn phiên kể cả Lead.

| Vai trò | Phạm vi sở hữu khi triển khai | Có thể bắt đầu khi |
|---|---|---|
| Lead Architect / PM | `AGENTS.md`, `PLAN.md`, `TASKS.md`, `ARCHITECTURE.md`, `PROGRESS.md`, yêu cầu và luồng nghiệp vụ. Điều phối ranh giới module. | Ngay, trên worktree tích hợp. |
| DBA | `DATABASE.md`, `docs/ERD.md`, Flyway migrations, `database/`. Chỉ DBA sửa một migration đang triển khai tại một thời điểm. | Ngay cho thiết kế. Migration sau khi chốt schema. |
| Security / Identity | Package `identity`, `security` và test tương ứng. Quản trị users/roles, xác thực, audit bảo mật. | Schema định danh và API đã thống nhất. |
| Backend Java / CRM | Package `members`, `membership`. CRM, InBody, vòng đời gói, công nợ phối hợp với Finance. Package `settings` theo hợp đồng Lead quản lý. | Hợp đồng schema/API. Gói có thu tiền dựa trên Finance. |
| Backend Java / Booking | Package `booking`, `access`. PT, nhóm lớp, phòng, lịch, điểm danh, QR/check-in. | Hợp đồng quyền gói và schema lịch. |
| Backend Java / Commerce | Package `commerce`. POS, kho, nhà cung cấp, thực đơn, đơn và dinh dưỡng. | Hợp đồng danh mục, sau đó cần lõi Finance cho thanh toán. |
| Backend Java / Finance | Package `finance`, `reporting`. Hóa đơn, thanh toán, công nợ, báo cáo, lương và hoa hồng mô phỏng. | Hợp đồng tài chính trước khi POS/đồ ăn/gói nối kết toán. |
| Backend Java / Facility | Package `equipment`, `notifications`. Thiết bị, sửa chữa, thông báo nội bộ. | Thiết bị làm độc lập sau nền tảng. Thông báo phụ thuộc sự kiện nghiệp vụ. |
| Frontend Developer | `frontend/src/{pages,services,routes,contexts,hooks}/` và kiểm thử đơn vị frontend. | Layout và các mẫu API đã định nghĩa. |
| UI/UX Designer | `frontend/src/{components,layouts,styles,assets}/`. Bố cục, token, thiết kế responsive. | Ngay ở bước thiết kế, tích hợp theo cấu trúc route. |
| Integration / DevOps | `backend/pom.xml`, wrapper, cấu hình app, `frontend/package*.json`, Vite config, env, README và cài đặt. | Chuẩn công cụ và body API lỗi đã thống nhất. |
| QA độc lập | `BUGS.md`, `TEST_REPORT.md`, `docs/TESTING_REPORT.md` và test xuyên module/Playwright. | Ngay cho tiêu chí, kiểm thử từ mốc chạy được. |
| Independent Reviewer | Đối chiếu yêu cầu, Java, UX, bằng chứng và tài liệu. Review, báo lỗi cho Lead. | Sau khi có bằng chứng QA. Dùng phiên độc lập với người triển khai phần được review. |

Bố trí triển khai dự kiến. Đợt 1 gồm Lead, DBA, Security và DevOps. Đợt 2 tiến hành CRM/gói, thiết bị, giao diện nền và Lead tích hợp. Đợt 3 xoay vòng Booking/check-in, Commerce, Finance và Frontend theo thứ tự phụ thuộc ở [TASKS.md](../../TASKS.md). Đợt 4 dành phiên cho QA và Reviewer cùng nhóm sửa lỗi. Phân vai thực tế của mốc kiểm kê ghi ở [PROGRESS.md](../../PROGRESS.md).

## Git Worktree

- `bai-tap-lon` là nhánh tích hợp. `main` để dành bàn giao khi được phép.
- Chốt commit nền để agent lấy được tài liệu và cấu hình. Với những đợt sửa đồng thời, mỗi nhóm dùng nhánh/worktree riêng, ví dụ `feature/schema`, `feature/identity`, `feature/booking`, `feature/ui-shell`. Thiết kế hiện tại dùng workspace chung với phạm vi tệp riêng.
- Khi triển khai, kiểm tra `git status --short --branch` và `git worktree list` rồi tạo worktree qua Orca trong workspace đã được cấp quyền. Cơ sở tham chiếu là commit đã ổn định trên `bai-tap-lon`. Mẫu lệnh cho đường dẫn có quyền ghi là `git worktree add -b feature/identity "<đường-dẫn-worktree>" bai-tap-lon`. Git metadata hiện ở repo chính bên ngoài workspace ghi, vì vậy tạo nhánh/worktree hoặc commit cần quyền ghi metadata thích hợp.
- Bàn giao commit chức năng và log kiểm tra. Lead kiểm diff và đưa commit đã duyệt về `bai-tap-lon` theo thứ tự migration, nền tảng, nghiệp vụ và QA. Mỗi worktree có schema DB test và bộ cổng riêng khi phải chạy đồng thời. Không dùng chung fixture có thể bị cập nhật.
- Lưu ghi chú bàn giao trong kết quả agent hoặc báo cáo giai đoạn. Giữ branch/worktree cho tới khi có quyết định dọn riêng.

## Mẫu giao và nhận việc

1. Lead ghi mục tiêu, ID nhiệm vụ, tệp được sửa, hợp đồng, tiêu chí và commit nền.
2. Agent trả danh sách tệp/commit, hợp đồng thực tế, lệnh đã chạy và kết quả, bằng chứng kiểm thử, vấn đề còn mở.
3. Lead rà xung đột schema/API, xác minh build và tích hợp phần đủ điều kiện. QA tái hiện trên commit tích hợp và cập nhật hồ sơ.
