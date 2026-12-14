# Tiến độ FITZONE GYM & YOGA

## Giai đoạn 1 · Kiểm kê và lập kế hoạch · 12/12/2026

Worktree hiện tại là `bai-tap-lon`. Worktree repo chính mở ở `main`. Cả hai trỏ đến `66f6ede` và commit đó không có tệp source. Kiểm tra bằng `git status --short --branch`, `git worktree list --porcelain`, `git ls-tree -r --name-only HEAD` và `git rev-parse`.

| Hạng mục | Kết quả thực tế |
|---|---|
| Máy | macOS 15.4.1, x86_64. Git 2.39.5 (Apple Git-154). |
| Java | Temurin 21.0.12.1. `java_home -V` chỉ liệt kê JDK 21. Cần JDK 17 để kiểm đúng runtime yêu cầu. |
| Maven | `mvn` chưa có trên PATH. Workspace chưa có Maven Wrapper. |
| Frontend | Node v26.4.0 và npm 11.17.0 có trên PATH. Chuẩn dự kiến Node 22 LTS từ 22.12 và lockfile npm. |
| MySQL | Client và server trên PATH đều thuộc Anaconda 5.7.24. Chưa thấy bản MySQL 8 trong các vị trí đã kiểm tra. |
| Docker và Homebrew | Không thấy Docker CLI trên PATH. Có Homebrew ở `/usr/local/bin/brew`. Docker là tùy chọn. |
| Cổng dev | Không có listener trên TCP 3306, 5173, 8080 khi chạy `lsof -nP -iTCP -sTCP:LISTEN`. |

**Agent thực tế.** Lead kiểm kê, lập kế hoạch, thống nhất kiến trúc và điều phối. Agent Database thiết kế DB và ERD. Agent API xây hợp đồng REST và quyền. Agent QA lập ma trận nghiệm thu và rà soát độc lập thiết kế. Ba agent làm trên nhóm tệp riêng trong worktree hiện tại. Lịch phân vai triển khai ở [docs/agents](docs/agents/README.md).

**Tệp đã chuẩn bị.** Tài liệu điều phối ở thư mục gốc, đặc tả và hướng dẫn ở `docs/`, hướng dẫn dữ liệu ở `database/README.md`. Xem [README](README.md) cho danh mục.

**Chức năng quan sát được.** Kiểm kê hỗ trợ worktree và chạy subagent. Các luồng ứng dụng, MySQL 8, build và trình diễn được theo dõi ở [TEST_REPORT.md](TEST_REPORT.md).

**Vướng mắc.** Cần JDK 17, Maven Wrapper và MySQL 8.4. Phải cấp đường dẫn và Git metadata có quyền ghi khi tạo worktree triển khai riêng. Xem [BUGS.md](BUGS.md) cho phát hiện qua rà soát. Phiên bản phụ thuộc và môi trường demo sẽ được khóa lúc khởi tạo.

**Mốc kế tiếp.** Giai đoạn 2 chốt migration, DTO theo endpoint, ranh giới kết toán và design system. Sau đó mới mở nhánh phát triển phụ thuộc và khởi tạo source.

**Kiểm tra tài liệu.** Lead kiểm đồ thị phụ thuộc của 32 nhiệm vụ và liên kết, khối code, khoảng trắng ở 19 tệp Markdown. Database đối chiếu tĩnh 48 bảng và 77 quan hệ khóa ngoại với ERD. Kết quả rà soát độc lập của QA ở [TEST_REPORT.md](TEST_REPORT.md).

## Giai đoạn 2 · Thiết kế · 12/12/2026

- Hoàn thành sáu migration Flyway V1–V6 và bản SQL độc lập cho 48 bảng. Dữ liệu demo có năm vai trò, gói, lịch, kho, món, hóa đơn và thiết bị. [Tài liệu MySQL](database/README.md)
- Chốt cấu trúc DTO, lỗi, phân quyền, hệ thống thiết kế và bản đồ route. [DTO](docs/DTO.md) · [Thiết kế giao diện](docs/UI_DESIGN.md)
- Sửa lỗi kiểu dữ liệu ngày trong SQL mẫu sau khi chạy MySQL thật. [Sổ lỗi](BUGS.md)

## Giai đoạn 3 · Khởi tạo · 12/12/2026

- Tạo Spring Boot, Maven Wrapper, React/Vite và cấu hình môi trường. Build sinh JAR và frontend dist.
- Đăng ký, đăng nhập BCrypt/JWT, đọc hồ sơ, thu hồi phiên, đổi mật khẩu và đặt lại mật khẩu tại quầy hoạt động. Quyền STAFF cấp qua API dành cho ADMIN. React có ba cổng hiển thị theo vai trò với dữ liệu hồ sơ thật.
- Kiểm build Java 17 và Node 22. Flyway chạy trên MySQL 8.4.11. Playwright kiểm tra Chromium desktop/mobile qua Vite đến MySQL. [Báo cáo](TEST_REPORT.md)
- Tiếp theo triển khai CRM, vòng đời gói, lõi hóa đơn và kết toán, check-in, PT/Yoga. CRUD tài khoản/nhân viên và UI cấp quyền STAFF tiếp tục theo [TASKS.md](TASKS.md).

## Giai đoạn 4 · CRM, gói tập, check-in và lịch · 12/12/2026

- Mã Java nằm trong `members/`, `membership/`, `finance/`, `settings/`, `access/` và `booking/`. Giao diện React có trang quầy, hồ sơ hội viên, gói, lịch lớp/PT và thao tác điểm danh. Thêm V7 chống trùng mã chuyển khoản đã xác nhận.
- Luồng quầy tạo hồ sơ, bán gói, thu từng phần, kích hoạt sau tất toán và check-in. Luồng hội viên đặt lớp Yoga/PT kiểm tra khung giờ, quyền gói và chỗ trống. PT hoàn thành buổi ghi số buổi đã dùng và hoa hồng mô phỏng.
- QA đã rà quyền hồ sơ, hóa đơn, truy cập của trainer, vòng đời thanh toán và đặt lịch đồng thời. Xem [báo cáo](TEST_REPORT.md) cho kết quả thực chạy và [sổ lỗi](BUGS.md) cho các bản sửa.
- Giai đoạn 5 tiếp nối POS, kho, món ăn, thiết bị, thông báo và báo cáo tổng hợp.

## Giai đoạn 5 · Kho, bán lẻ, món ăn, thiết bị và báo cáo · 12–13/12/2026

- Backend và React triển khai kho theo lô, POS, thực đơn, đơn món, hồ sơ thiết bị và bảo trì, dashboard, tài chính, báo cáo và hộp thư nội bộ.
- Thu tại quầy khóa hóa đơn, đơn và tài nguyên tồn kho. Đã kiểm đối soát doanh thu với từng khoản đã xác nhận. Không cần thay đổi schema V1–V7.
- Đã kiểm luồng thu bán lẻ, đặt món, bảo trì và báo cáo trên MySQL. Sửa điều kiện thời điểm hoàn thành bảo trì và bảo toàn sự cố chưa sửa sau review độc lập. [Báo cáo kiểm thử](TEST_REPORT.md)
- Giai đoạn 6 tập trung hoàn thiện giao diện và hợp nhất trải nghiệm các vai trò. [Kế hoạch](PLAN.md)

## Giai đoạn 6 · Dashboard, cổng hội viên và đặt món · 13/12/2026

- Dashboard mặc định ở khu vực vận hành, có bộ lọc kỳ phân tích, bảng số liệu biểu đồ và cảnh báo theo quyền. Tệp chính `DashboardPage.tsx` và `ReportCharts.tsx`.
- Thêm module Java `memberportal` và `MemberHomePage.tsx` để hội viên xem gói, lịch, check-in, thông báo, công nợ và đơn món từ MySQL.
- Nâng cấp `FoodMenuPage.tsx`, giỏ theo phiên và tiến trình đơn. `WorkspaceLayout.tsx` dùng sidebar desktop và menu thu gọn có hỗ trợ bàn phím trên điện thoại, máy tính bảng.
- Maven 36/36, Vitest 34/34, Vite build đạt. Chromium đã kiểm các luồng UI ở năm chiều rộng. [Chi tiết kiểm thử](TEST_REPORT.md#giai-đoạn-6--dashboard-cổng-hội-viên-và-đặt-món--13122026)
- Các liên kết cảnh báo mở danh sách chung. Giai đoạn 7 tiếp tục tích hợp và hồi quy xuyên module, theo dõi phần Nhân viên và Cài đặt còn lại. [Danh sách nhiệm vụ](TASKS.md)

## Giai đoạn 7 · Tích hợp xuyên module · 13/12/2026

- Khởi chạy React, Spring Boot và MySQL trên schema riêng, áp dụng Flyway V1–V7. Kiểm thêm cài mới bằng `database/schema.sql` và `database/sample_data.sql`.
- Sửa API giờ trống PT theo giờ CLB, giữ thời lượng hội viên đã chọn khi gửi đặt PT và cập nhật nút điểm danh ở trang đang mở khi đến giờ học.
- Rà soát độc lập theo ba nhóm API/nghiệp vụ, trình duyệt/phân quyền và SQL/đối soát. Bổ sung `phase7-browser.mjs`, `phase7-commerce-browser.mjs` và `phase7-equipment-browser.mjs`.
- Bảy luồng nghiệp vụ đạt qua HTTP và Chromium trên MySQL, kiểm đăng nhập và điều hướng đủ năm vai trò. Maven đạt 37 ca, Vitest đạt 36 ca và Vite build thành công. Truy vấn đối soát không tìm thấy lệch hóa đơn hoặc tồn kho bán lẻ. [Bằng chứng và lệnh chạy lại](TEST_REPORT.md)
- Quy trình liên kết hồ sơ CRM đã tạo tại quầy với tài khoản đăng ký sau đó còn mở. Giai đoạn 8 tiếp tục vòng QA và nghiệm thu toàn bộ yêu cầu, gồm các phần còn thiếu về Nhân viên, quản trị vai trò và Cài đặt. [Sổ lỗi](BUGS.md)

## Giai đoạn 8 · Khôi phục Worktree và nghiệm thu · 13–14/12/2026

- Khôi phục liên kết Git về repository gốc và xác nhận `git worktree list`, `git fsck`. Đối chiếu nội dung ba bản, đồng bộ 19 tệp thay đổi và giữ các bản sao lưu trước khi đồng bộ. Workspace `bai-tap-lon` trở lại là thư mục chính thức. Nhánh vẫn ở commit ban đầu và mã nguồn ứng dụng vẫn nằm trong các tệp chưa commit.
- Bổ sung liên kết hội viên đã xác minh, quản lý nhân viên, phân vai, giờ mở cửa, phân công hội viên cho PT và xem lịch lớp theo tuần.
- Maven 41/41, Vitest 41/41, Vite build thành công. Đã chạy bảy luồng HTTP và Chromium cùng kiểm thử quản trị, liên kết hồ sơ và lịch tuần từ Workspace chính thức. [Báo cáo kiểm thử](TEST_REPORT.md)
- Giai đoạn 9 tiếp tục đóng gói bản cài, báo cáo Word/PDF và hướng dẫn bảo vệ bài tập lớn.
