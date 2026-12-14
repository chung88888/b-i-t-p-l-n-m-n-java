# Báo cáo kiểm thử FITZONE

## Giai đoạn 8 · Hồi quy và nghiệm thu · 13–14/12/2026

Chạy trên Workspace `bai-tap-lon` đã khôi phục, với Java 17, Node 22, MySQL 8.4.11 và Playwright/Chromium. Backend nghiệm thu dùng schema riêng `fitzone_phase8` tại cổng 8088. Vite dùng cổng 5182.

| Phạm vi | Kết quả thực chạy |
|---|---|
| Build | Maven `clean verify` đạt 41 ca, 0 lỗi và 0 bỏ qua, gồm đặt lịch và kho trên MySQL. Vitest đạt 41/41 ca với 2 worker. TypeScript và Vite build thành công. |
| Nghiệp vụ | Bộ hồi quy độc lập chạy xong năm kịch bản HTTP và Chromium, phủ 7/7 luồng, cả năm vai trò và tệp Excel. |
| Hồ sơ hội viên và JWT | Mã mới thay mã cũ, email khác bị từ chối, thời hạn 10 phút và hai yêu cầu tranh cùng mã chỉ có một liên kết thành công. JWT cũ bị thu hồi, gói vẫn ở hồ sơ CRM gốc. Hồ sơ đã có nghiệp vụ giữ nguyên khi yêu cầu bị từ chối. |
| Nhân sự và CLB | Chromium xác nhận tạo và sửa tài khoản, cập nhật quyền STAFF sau đăng nhập, tìm và lưu trữ hồ sơ. MANAGER bị giới hạn phạm vi ở 390 px. Giờ giao nhau bị từ chối, cấu hình nhắc hạn được lưu và khôi phục trong schema kiểm thử. |
| Liên kết, PT và lịch tuần | Chromium cấp mã tại quầy, hội viên nhập mã và đăng nhập về đúng mã hồ sơ gốc. Quản lý phân công và PT xem InBody của hội viên được giao. Lịch tuần gọi API theo thứ Hai giờ Việt Nam, đổi tuần và vừa khung 390 px. |
| Migration và sơ đồ | MySQL đã chạy V1–V8. Đối chiếu tĩnh snapshot SQL với tám migration cho 49 bảng, 78 khóa ngoại và 79 CHECK. |

Các kịch bản bổ sung `scripts/phase8-member-link.mjs`, `scripts/phase8-member-browser.mjs` và `scripts/phase8-staff-browser.mjs` chạy trên schema demo dành riêng cho kiểm thử. Đặt `FITZONE_TEST_URL=http://127.0.0.1:8088` và `FITZONE_BROWSER_URL=http://127.0.0.1:5182`. Dùng `FITZONE_PLAYWRIGHT_MODULE` như hướng dẫn Giai đoạn 7.

Trình duyệt kiểm thực tế là Chromium. Nếu hai hồ sơ đều đã có nghiệp vụ, nhân viên phải đối chiếu dữ liệu. Giai đoạn 9 còn báo cáo Word/PDF, kịch bản bảo vệ và kiểm tra gói bàn giao.

## Giai đoạn 7 · Tích hợp xuyên module · 13/12/2026

Java 17.0.21.1, Maven 3.9.11, Node 22.22.0, MySQL 8.4.11 và Playwright/Chromium. Vite ở cổng 5178 chuyển các request tới Spring Boot ở 8086, dùng schema `fitzone_phase7`. Kiểm đường cài SQL thuần trên `fitzone_phase7_sql` riêng.

| Phạm vi | Bằng chứng thực chạy |
|---|---|
| Build | Maven `clean verify` đạt 37 ca, 0 lỗi và 0 bỏ qua, có kiểm đặt lịch và kho đồng thời trên MySQL. Vitest đạt 36 ca, Vite build thành công. |
| Flyway và SQL bàn giao | Flyway ghi thành công V1–V7 trên thử nghiệm tích hợp. SQL cài sạch gồm 48 bảng, 77 khóa ngoại và 79 CHECK. Năm tài khoản demo có mật khẩu băm BCrypt. Các phép thử SQL âm từ chối email và mã chuyển khoản trùng khác hoa thường, tồn âm, sai chủ gói và hóa đơn thiếu nguồn. |
| Đối soát | SQL độc lập ghi nhận 5.170.000 ₫ đã thu và 900.000 ₫ công nợ từ seed. Sau các luồng trên schema tích hợp, truy vấn không tìm thấy hóa đơn lệch tổng thanh toán, lô lệch sổ kho hay đơn hàng hoàn thành thiếu hóa đơn đã thu đủ. |
| HTTP | Hai kịch bản Giai đoạn 4 và 5 chạy tuần tự qua proxy Vite. Đạt bảy luồng, bao gồm chống đặt trùng, thu lặp, chuyển trạng thái và xác nhận thanh toán khi thiếu tồn. |
| UI CRM, Yoga, PT và công nợ | Nhân viên tạo hồ sơ, bán gói, check-in bằng mã và QR demo. Hội viên đặt Yoga và PT, PT phụ trách điểm danh và hoàn thành khi trang mở từ trước giờ bắt đầu. Một suất trừ đúng một buổi từ 8 còn 7 và giải phóng chỗ giữ. Thu từng phần 100.000 ₫ làm doanh thu gói tăng đúng số đó và giảm số dư tương ứng. Lần thu cuối đóng công nợ. |
| UI đặt món và POS | Hội viên 390 px chọn món, sửa số lượng, thấy dinh dưỡng, đặt và theo dõi tới bước đã nhận món. Quầy thu và cập nhật trạng thái. POS nhập 7, bán 1 qua chuyển khoản và đối chiếu còn 6, có giao dịch trong sổ thu. |
| UI thiết bị và báo cáo | Báo hỏng, tạo lịch, hoàn thành sửa chữa với chi phí 370.000 ₫, ghi ngày bảo trì tiếp theo và giữ lịch sử. Báo cáo tải XLSX thành công, tổng theo ba kỳ và năm cột tiền khớp API. Đã kiểm 1440 và 390 px. |
| Vai trò và responsive | Playwright đăng nhập và kiểm quyền hiển thị của ADMIN, MANAGER, STAFF, TRAINER và MEMBER, với các chiều rộng 390, 768, 1280 và 1440 px. Spring kiểm việc từ chối quyền và giới hạn dữ liệu theo chủ sở hữu trong các bài API. |

Ba lỗi đặt lịch có ca hồi quy. MySQL xác nhận tìm lịch PT chỉ trả khoảng trong giờ CLB. Trình duyệt gửi và đọc lại buổi đúng 60 giây trong một khoảng rảnh dài hơn. Nút điểm danh và hoàn thành đã xuất hiện khi qua giờ bắt đầu trên trang mở sẵn. [BUG-020 đến BUG-022](BUGS.md#lỗi-đã-xác-nhận)

### Chạy lại

Các kịch bản tạo dữ liệu. Dùng schema đã nạp seed dành riêng cho thử nghiệm. Chạy backend ở cổng 8086, Vite ở cổng 5178 với `API_PROXY_TARGET=http://127.0.0.1:8086`. Hai kịch bản HTTP đặt giờ CLB 24/7 cho fixture. Chạy tuần tự vì các ca đối soát so sánh doanh thu trước và sau thao tác.

```sh
FITZONE_TEST_URL=http://127.0.0.1:5178 node scripts/phase4-smoke.mjs
FITZONE_TEST_URL=http://127.0.0.1:5178 node scripts/phase5-smoke.mjs

qa_tools="$(mktemp -d)"
npm install --prefix "$qa_tools" playwright
"$qa_tools/node_modules/.bin/playwright" install chromium
export FITZONE_PLAYWRIGHT_MODULE="$qa_tools/node_modules/playwright/index.mjs"
node scripts/phase7-browser.mjs
node scripts/phase7-commerce-browser.mjs
node scripts/phase7-equipment-browser.mjs
```

Các ca trình duyệt mặc định dùng hai cổng kiểm thử trên. [Ma trận nghiệm thu](docs/TESTING_REPORT.md#bảy-luồng-nghiệp-vụ-bắt-buộc)

Đã tái hiện trường hợp tạo hồ sơ tại quầy rồi tự đăng ký cùng email tạo hai ID hội viên. Quy trình liên kết tài khoản cần xác minh chủ hồ sơ, theo [BUG-023](BUGS.md#lỗi-đã-xác-nhận). CRUD Nhân viên, quản trị người dùng/vai trò và giao diện Cài đặt tiếp tục được theo dõi.

## Giai đoạn 6 · Dashboard, cổng hội viên và đặt món · 13/12/2026

Kiểm thử bằng Java 17.0.21.1, Maven 3.9.11, Node 22.22.0, MySQL 8.4.11 và Playwright/Chromium. Server kiểm thử dùng schema riêng đã chạy Flyway và nạp dữ liệu demo.

| Phạm vi | Bằng chứng thực chạy |
|---|---|
| Backend | `./mvnw clean verify` đạt 36 ca, 0 lỗi và 0 bỏ qua, gồm các bài kiểm MySQL về đặt lịch và tồn kho. MockMvc xác nhận tổng quan hội viên chỉ trả dữ liệu của phiên hiện tại và chặn STAFF. |
| Frontend | `npm test` đạt 34/34 ca trong 7 suite. `npm run build` thành công. Dashboard, cổng hội viên và thực đơn có chunk riêng theo tuyến. |
| Dashboard | Chromium xác nhận KPI lấy từ API, chuyển biểu đồ 7 ngày/12 tháng, mở bảng bằng bàn phím, lọc kỳ tự chọn, khoảng trống dữ liệu, điều hướng lịch sử và quyền ADMIN/STAFF. |
| Hội viên | Đăng nhập và đọc thành công mã hội viên, gói đang dùng, lịch sắp tới và đơn món mới nhất từ MySQL. Thử liên kết từ tổng quan sang lịch. |
| Đặt món | Tìm và xóa lọc, mở chi tiết món bằng bàn phím, ảnh dự phòng, giỏ và dinh dưỡng giữ khi chuyển trang, tách giỏ theo phiên, chặn giờ ngoài khung mở cửa, gửi đơn hợp lệ và xem tiến trình. |
| Responsive và điều hướng | Kiểm 320, 390, 768, 1024 và 1440 px. Các trang trong lượt kiểm không tràn ngang hoặc báo lỗi console. Menu mobile giữ tiêu điểm khi mở, trả tiêu điểm khi dùng Escape và đóng khi chuyển sang desktop. |

Rà soát độc lập phần điều hướng, Dashboard và đặt món chưa ghi nhận lỗi chặn. Các liên kết cảnh báo Dashboard mở danh sách nghiệp vụ tương ứng. Các trang Nhân viên và Cài đặt vẫn được theo dõi ở U05. [Danh sách nhiệm vụ](TASKS.md)

## Giai đoạn 5 · Kho, bán lẻ, đồ ăn, thiết bị và báo cáo · 12–13/12/2026

Bộ công cụ Java 17.0.21.1, Maven 3.9.11, Node 22.22.0, MySQL Community 8.4.11 và Chromium với Playwright. Dùng schema thử nghiệm riêng cho HTTP, tranh chấp kho và tranh chấp đặt lịch.

| Phạm vi | Bằng chứng thực chạy |
|---|---|
| Maven | `./mvnw clean verify` thành công, 34 ca, 0 lỗi và 0 bỏ qua khi cấu hình hai schema MySQL. |
| Frontend | `npm test` đạt 27/27 ca trong 5 suite, `npm run build` thành công trên Node 22. Báo cáo và các trang thương mại tách mã theo tuyến. |
| Kho/POS | JUnit và HTTP kiểm nhập/xuất FEFO nhiều lô, quyền STAFF, snapshot tên/giá, hủy hóa đơn chưa thu, lặp khóa và hai yêu cầu cạnh tranh cùng tồn. Lần thu thiếu hàng giữ số dư hóa đơn, tồn và trạng thái đơn. |
| Đặt món | Spring MockMvc và HTTP kiểm lọc thực đơn, dinh dưỡng, thời gian nhận, xác nhận quầy, cập nhật tồn, chuyển trạng thái, hủy trước thu và quyền chỉ chủ đơn đọc. Thông báo xác nhận/hoàn thành xuất hiện cho chính chủ. |
| Thiết bị | HTTP chạy tạo thiết bị, ghi hỏng, lên lịch, hoàn thành, cập nhật lịch tiếp theo và tra lịch sử chi phí. Sau sửa BUG-019, hoàn thành trước thời điểm tạo phiếu trả 422 và bảo trì định kỳ giữ sự cố mới chưa sửa. |
| Báo cáo | HTTP đối chiếu doanh thu tăng đúng 100.000 VND bán lẻ và 124.000 VND đồ ăn trong bộ kiểm. Không tăng trước thanh toán hoặc khi thu thất bại. Đã đọc được dashboard, xếp hạng, báo cáo hội viên, lương/hoa hồng và XLSX. JUnit mở lại workbook và kiểm tiền lớn nguyên vẹn. |
| Nhắc nội bộ | MySQL ghi cảnh báo tồn thấp qua tác vụ định kỳ. Đã đối chiếu thông báo đơn món và giới hạn đánh dấu đã đọc theo người nhận. |
| Playwright | Xác nhận CRUD thiết bị, ghi hỏng/sửa chữa và lưu lịch sử. Dashboard hiển thị biểu đồ, tải Excel, chuyển tab xếp hạng/lương PT, đọc tài chính và hộp thư. Kho/POS và thực đơn đã qua tạo sản phẩm, nhập lô, lọc món, thao tác giỏ, POS thanh toán chuyển khoản và đơn món thanh toán tiền mặt tại quầy. Hội viên trên mobile thấy đơn món hoàn thành sau đủ các bước. Desktop và mobile 390 px không tràn ngang ở các màn hình đã thử. |
| Hồi quy Giai đoạn 4 | Chạy lại tạo hồ sơ, thu từng phần, tất toán đồng thời, kích hoạt gói và công nợ sau khi nối chung thanh toán POS/FOOD. |

Chạy lại với `FITZONE_TEST_URL=http://127.0.0.1:8083 node scripts/phase5-smoke.mjs` trên schema MySQL thử nghiệm đã nạp seed. Script tạo bản ghi và mở giờ CLB trong schema đó. Dùng `FITZONE_BOOKING_MYSQL_URL`, `FITZONE_RETAIL_MYSQL_URL`, `DB_USER` và `DB_PASSWORD` để bật hai bộ kiểm MySQL của Maven.

## Giai đoạn 4 · Nghiệp vụ cốt lõi · 12/12/2026

Java 17.0.21.1, Maven 3.9.11, Node 22.22.0, MySQL 8.4.11 và Chromium Headless qua Playwright. QA độc lập đã đọc điều kiện khóa, vòng đời gói, giới hạn quyền và mã giao dịch. Kiểm thử thực hiện trên schema tạm.

| Phạm vi | Kết quả đã chạy |
|---|---|
| Backend | `./mvnw clean verify` thành công với 24 ca, 0 lỗi, 0 bỏ qua. Có 3 ca MySQL thật về tranh chỗ cuối, trùng lịch PT/phòng/hội viên, quyền gói, suất PT cuối, điểm danh và hoa hồng. |
| Frontend | `npm test` 24/24 và `npm run build` thành công. |
| MySQL | Flyway V7 thành công trên schema đã có V1–V6. MySQL xác nhận dữ liệu InBody lưu ciphertext/nonce và lượt từ chối có mã audit riêng. |
| HTTP CRM/gói/check-in | Tạo/tìm hội viên, thu một phần, tất toán, chống lặp cùng khóa và trùng mã ngân hàng, công nợ, CRUD gói và giữ gói đã dùng, gia hạn/nâng cấp/chuyển nhượng/hủy, bảo lưu/kết thúc, mã hội viên/QR, chặn hội viên vô hiệu và gói hết hạn. |
| HTTP Yoga/PT | Hội viên đặt lớp và PT, chặn đặt đè. Trainer điểm danh Yoga và hoàn thành PT lặp lại nhưng chỉ trừ một buổi. |
| Playwright | Nhân viên tạo hồ sơ, bán gói, tất toán và check-in. Các lượt kiểm tra khác gồm tìm/sửa hội viên, InBody, tạo lớp, đặt/hủy Yoga và PT, QR mô phỏng và ca làm PT. Đã thử giao diện hội viên ở 390 px. |

Chạy lại smoke bằng `FITZONE_TEST_URL=http://127.0.0.1:8082 node scripts/phase4-smoke.mjs` từ thư mục gốc với backend trỏ vào schema MySQL thử nghiệm đã nạp dữ liệu mẫu. Script tạo các bản ghi kiểm thử và mở toàn bộ khung giờ trong schema đó. Tùy chọn `--finance-only` chỉ chạy CRM và kết toán gói. Ca MySQL của Maven sử dụng `FITZONE_BOOKING_MYSQL_URL`, `DB_USER` và `DB_PASSWORD` của schema kiểm thử riêng.

Bốn luồng nghiệp vụ từ đặt đồ ăn, POS, tài chính tổng hợp đến thiết bị tiếp tục ở các giai đoạn sau. [Ma trận nghiệm thu](docs/TESTING_REPORT.md)

## Giai đoạn 2 và khởi tạo · 12/12/2026

Môi trường macOS 15.4.1 x86_64, Java 17.0.21.1, Maven Wrapper 3.9.11, Node 22.22.0 và MySQL Community 8.4.11. Dùng hai schema thử nghiệm riêng cho Flyway và SQL độc lập. Kiểm thử Spring MockMvc dùng H2 trong tiến trình test. Kiểm thử tích hợp dùng JAR kết nối MySQL qua loopback.

| Kiểm tra | Lệnh hoặc điều kiện | Kết quả đã quan sát |
|---|---|---|
| Build Spring Boot | `./mvnw clean verify` trên Java 17 | Thành công. 11 ca JUnit, gồm 8 ca Spring MockMvc xác thực và 3 ca hợp đồng HTTP. Tạo JAR có thể chạy. |
| Build React | Cài lockfile bằng `npm ci --offline` trong thư mục sạch với cache đã nạp, sau đó `npm test` và `npm run build` | Thành công trên Node 22.22.0. 17 ca Vitest, TypeScript và Vite build đạt. |
| Flyway | Chạy JAR vào schema MySQL rỗng | Áp dụng V1–V6, ghi 6 dòng thành công trong `flyway_schema_history`. Hibernate xác thực các entity đã ánh xạ. Health trả HTTP 200. |
| SQL độc lập | Nhập `database/schema.sql` và `database/sample_data.sql` vào schema MySQL riêng | 48 bảng, 77 khóa ngoại, 5 tài khoản demo, 8 gói tập, 9 món. Chạy lại thành công sau sửa ép kiểu dữ liệu ngày. |
| Dữ liệu tài chính mẫu | Tổng khoản thu xác nhận từ payments và invoices sau nạp seed vào schema Flyway | FOOD 118.000, MEMBERSHIP 2.640.000, PT 2.400.000, RETAIL 12.000 VND. Đây là đối chiếu cơ sở dữ liệu, API báo cáo sẽ triển khai ở mốc sau. |
| Xác thực qua Vite và MySQL | Gọi API qua proxy Vite cho ADMIN, MANAGER, STAFF, TRAINER, MEMBER | Mỗi tài khoản đăng nhập, đọc hồ sơ và đăng xuất được. Token bị thu hồi trả HTTP 401. MEMBER bị từ chối khi xem hàng đợi reset với HTTP 403. Tham số trang sai kiểu trả HTTP 400. |
| Chromium desktop và mobile | Playwright với viewport 1440x900 và 390x844 | Đăng ký, cổng hội viên, lỗi mật khẩu hiện tại, đổi mật khẩu, cấp mã đặt lại tại quầy, đăng nhập lại, đăng xuất và hai trang 403/404. Kiểm tra không tràn ngang trên màn hình điện thoại. |

Rà soát độc lập đã bổ sung kiểm thử phạm vi MANAGER, nhật ký truy cập hàng đợi, lỗi tham số HTTP 400 và xử lý phiên bị thu hồi. Các phát hiện và lần chạy lại được ghi ở [BUGS.md](BUGS.md). Flyway báo MySQL 8.4 nằm ngoài phạm vi đã kiểm chứng của bản thư viện được Spring Boot quản lý. Sáu migration và khởi động lại được kiểm thực tế trên 8.4.11.

Bảy luồng tích hợp nghiệp vụ trong [ma trận nghiệm thu](docs/TESTING_REPORT.md) thuộc các giai đoạn triển khai sau. Các kết quả trên xác nhận phần khởi tạo và xác thực của bản hiện tại.

## Bản ghi giai đoạn 1 — 12/12/2026, Asia/Ho_Chi_Minh

Kiểm tra trên macOS, trong worktree Orca `bai-tap-lon` tại commit `66f6ede`. Lúc bắt đầu, worktree sạch và chưa có mã nguồn ứng dụng. Các kết quả bên dưới là kết quả khảo sát môi trường. Chúng chưa chứng minh bất kỳ chức năng ứng dụng nào.

| Nội dung | Lệnh đã chạy | Kết quả quan sát |
|---|---|---|
| Workspace và Git | `pwd`, `git status --short --branch`, `git log -1 --oneline`, `git worktree list`, `ls -la` | `main` và `bai-tap-lon` cùng ở `66f6ede`. Worktree hiện tại chỉ có metadata Git tại thời điểm bắt đầu |
| Java | `java -version`, `javac -version`, `/usr/libexec/java_home -V` | Temurin 21.0.12.1, x86_64. Danh sách JDK đăng ký chưa có JDK 17 |
| Maven | `command -v mvn` | Không tìm thấy trên PATH |
| Node và npm | `node --version`, `npm --version` | 26.4.0 và 11.17.0 |
| MySQL | `mysql --version`, `mysqld --version` | Client và binary server đều là 5.7.24 của Anaconda. Chưa xác nhận MySQL 8 |
| Cổng | `lsof -nP -iTCP:<port> -sTCP:LISTEN` đối với 3306, 8080 và 5173 | Không có listener được lệnh liệt kê cho các cổng kiểm tra tại thời điểm khảo sát |
| Docker và Homebrew | `command -v docker`, `command -v brew` | Docker không nằm trên PATH, Homebrew có tại `/usr/local/bin/brew` |

## Trạng thái chạy kiểm thử ứng dụng

| Phạm vi | Trạng thái | Lý do |
|---|---|---|
| Maven build và JUnit/Mockito | Chưa chạy | Chưa có mã nguồn backend và bộ công cụ đích |
| MySQL, Flyway và Spring Boot Test | Chưa chạy | Chưa có schema/migration và chưa xác nhận MySQL 8 |
| npm build | Chưa chạy | Chưa có frontend, manifest và lockfile |
| REST API, Playwright và duyệt UI | Chưa chạy | Chưa có ứng dụng để khởi chạy |
| 7 luồng tích hợp và đóng gói | Chưa chạy | Chưa có bản triển khai |

Kiểm tra tĩnh ba tài liệu QA đã xác nhận liên kết nội bộ, cấu trúc bảng Markdown và 43 ID ca duy nhất, gồm đủ 7 luồng E2E.

Xem [ma trận kiểm thử và tiêu chí nghiệm thu](docs/TESTING_REPORT.md) và [sổ lỗi](BUGS.md).

## Rà soát độc lập thiết kế

QA đã đối chiếu kế hoạch, kiến trúc, ERD, schema và API. Bảy phát hiện thiết kế BUG-001 đến BUG-007 đã được tái kiểm trên tài liệu đã sửa. Đối chiếu tự động xác nhận thứ tự khóa khi thu tiền gói/PT, sáu mã quyền tác vụ STAFF trong API và thiết kế DB, endpoint cấp quyền chỉ cho ADMIN và phụ thuộc P00 trước đăng ký gói/POS/đặt món. Kiểm tra tệp tương đối và cặp hàng rào khối code trên 19 tài liệu Markdown không phát hiện lỗi. Chi tiết bằng chứng ở [sổ lỗi](BUGS.md). Các ca xác minh lúc chạy vẫn chờ triển khai.

## Nhật ký chạy cho các giai đoạn tiếp theo

Mỗi lần chạy ghi ngày giờ, commit, phiên bản JDK/Node/MySQL, lệnh, mã thoát, tổng số ca theo kết quả, ID ca bị chặn/bỏ qua, và đường dẫn log hoặc ảnh đã loại thông tin nhạy cảm. Khi kiểm thử lại, ghi thêm mã lỗi và commit sửa. Ghi nhận từng lần chạy để giữ được lịch sử trước và sau khi sửa.

| Ngày giờ | Commit | Lệnh hoặc ca | Kết quả | Bằng chứng | Lỗi liên quan |
|---|---|---|---|---|---|
| | | | | | |
