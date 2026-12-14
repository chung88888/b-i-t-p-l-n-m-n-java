# Sổ theo dõi lỗi FITZONE

## Lỗi đã xác nhận

| Mã lỗi | Module | Mức độ | Trạng thái | Phụ trách | Bằng chứng và kiểm thử lại |
|---|---|---|---|---|---|
| BUG-001 | Kế hoạch tính năng | Trung bình | Đã đóng | Lead | Tái kiểm `TASKS.md` thấy F04/U05 giao backend và UI Nhân viên, Cài đặt. `ARCHITECTURE.md` có module settings và phạm vi cấu hình. |
| BUG-002 | Thứ tự tích hợp | Trung bình | Đã đóng | Lead | Tái kiểm `TASKS.md` thấy D01 đối chiếu thiết kế tĩnh. F01 xác minh migration/schema rỗng bằng toolchain đích. |
| BUG-003 | Thanh toán và khóa DB | Cao | Đã đóng | Database & API | Tái kiểm hai tài liệu cùng quy định khóa hội viên và gói trước hóa đơn gói/PT. Gửi lại giao dịch giữ ID và nội dung khoản thu, số dư theo thời điểm truy vấn. Kiểm tra thực thi ở TX-03 và TX-06. |
| BUG-004 | Hợp đồng API và schema | Trung bình | Đã đóng | API & Database | Tái kiểm thấy enum đồng nhất, DTO gói có đơn vị DAY/MONTH, nhập kho nhận thông tin lô và món nhận nhiều category IDs. |
| BUG-005 | Báo cáo | Trung bình | Đã đóng | API | Tái kiểm hợp đồng xuất XLSX, định dạng tệp và kiểu nội dung. Chạy xuất thật ở FIN-01 sau triển khai. |
| BUG-006 | QR và khôi phục mật khẩu | Cao | Đã đóng | API & Database | Tái kiểm endpoint phát QR hết hạn, khóa tiêu thụ một lần và bảng yêu cầu đặt lại. Phần triển khai cần vượt ACCESS-01 và AUTH-01. |
| BUG-007 | Quyền tác vụ nhân viên | Cao | Đã đóng | API & Database | Bản đầu dùng diễn đạt theo quyền tác vụ nhưng chưa có cơ chế cấp riêng. Tái kiểm thiết kế có bảng cấp quyền, endpoint chỉ cho ADMIN thay đổi, mã quyền đồng nhất và thu hồi phiên. Kiểm tra thực thi ở AUTH-03/STAFF-01. |
| BUG-008 | MySQL seed | Cao | Đã đóng | Database | MySQL 8.4.11 báo lỗi 1267 khi UNION cột ngày với biến phiên dạng chuỗi. Ép kiểu tường minh, chạy lại seed trên MySQL và xác nhận dữ liệu. |
| BUG-009 | Xác thực và phân quyền | Trung bình | Đã đóng | API | Hàng đợi reset thiếu audit truy cập. Scope MANAGER bao gồm tài khoản không có vai trò và cho xem grants của tài khoản STAFF kiêm ADMIN/MANAGER. Hai ca Spring MockMvc xác nhận lỗi trước sửa và đạt sau sửa. |
| BUG-010 | Giao diện xác thực | Trung bình | Đã đóng | Frontend | Phiên thu hồi ở form đổi mật khẩu/cấp mã vẫn giữ phiên UI. Ca Vitest xác nhận chỉ lỗi phiên xóa phiên, sai mật khẩu hiện tại tiếp tục hiển thị tại form. |
| BUG-011 | Hợp đồng HTTP | Trung bình | Đã đóng | Lead | Query sai kiểu trả HTTP 500 trước sửa. MockMvc xác nhận trả HTTP 400 và mã MALFORMED_REQUEST sau sửa. |
| BUG-012 | Tài liệu cài đặt | Thấp | Đã đóng | Lead | README cũ mô tả mã nguồn và seed ở tương lai. QA tái kiểm hướng dẫn hiện tại với Flyway, .env và SQL demo. |
| BUG-013 | Đặt lịch | Trung bình | Đã đóng | Booking | Ca MySQL tái hiện lỗi 500 do thiếu khoảng cách trong truy vấn lấy PT sau tạo. Đã sửa truy vấn và chạy lại 3 ca tích hợp. |
| BUG-014 | Hóa đơn gói | Cao | Đã đóng | Lead / CRM | Nâng cấp trả một phần và lưu trữ hội viên đang trả dở có thể làm khoản thu mắc kẹt. Đã yêu cầu nâng cấp trả đủ trong một lần, chặn vô hiệu/lưu trữ khi còn khoản thu dở và kiểm lại bằng H2/MySQL. |
| BUG-015 | Bảo lưu | Cao | Đã đóng | Lead | Gia hạn đã thanh toán có thể chồng với kỳ trước sau khi kéo dài bảo lưu. Đã kiểm chồng kỳ, ngày bảo lưu lặp và khoảng còn hiệu lực của những kỳ bảo lưu khác. HTTP xác nhận từ chối chồng kỳ. |
| BUG-016 | Thu tiền | Cao | Đã đóng | Frontend / Lead | Timeout khi đóng/mở hộp thoại có thể tạo khóa khác cho cùng khoản thu. Giữ yêu cầu đang chờ theo phiên và hóa đơn, bổ sung ràng buộc V7 chống lặp mã ngân hàng. Vitest và HTTP đã chạy lại. |
| BUG-017 | Lịch sử và quyền | Trung bình | Đã đóng | Lead / QA | Giữ giờ/PT/phòng của lớp đã có lịch sử. Ẩn hóa đơn trong hồ sơ gói với STAFF không có quyền thu, giữ riêng cờ hủy hóa đơn chưa thu. |
| BUG-018 | Check-in | Trung bình | Đã đóng | CRM | Lượt bị từ chối thiếu audit. Nay ghi người thao tác và mã lỗi sau rollback, không lưu mã QR gốc. Đã kiểm hồi quy và truy vấn trên MySQL. |
| BUG-019 | Bảo trì thiết bị | Trung bình | Đã đóng | Lead | HTTP tái hiện trả 200 cho thời điểm hoàn thành trước khi tạo phiếu. Đã thêm kiểm thời gian. Hoàn thành bảo trì định kỳ giữ sự cố chưa sửa, phiếu sửa chỉ đóng lỗi đã tồn tại lúc mở phiếu. HTTP trên bản sửa trả 422 đúng và giữ sự cố chưa xử lý. |
| BUG-020 | Lịch PT và giờ CLB | Trung bình | Đã đóng | Backend | MySQL tái hiện API trả khoảng tới 16:00 UTC trong khi CLB đóng 15:00. Giờ trống đã cắt theo giờ CLB. Kiểm lại giờ kết thúc và thời lượng tối thiểu. |
| BUG-021 | Thời lượng buổi PT | Cao | Đã đóng | Frontend | Form cũ gửi cả cửa sổ PT rảnh. Nay chọn đúng thời lượng. Vitest kiểm khoảng trống 8 giờ và đặt 60 phút. Playwright gửi và đọc lại buổi đúng 60 giây trong một cửa sổ dài hơn. |
| BUG-022 | Điểm danh theo giờ bắt đầu | Trung bình | Đã đóng | Frontend | Mở trang lớp trước giờ bắt đầu, Playwright chờ thêm 14 giây sau giờ bắt đầu và nút vẫn chưa xuất hiện. Sau sửa, trang đang mở cập nhật nút điểm danh Yoga và hoàn thành PT, cả hai thao tác được chấp nhận. |
| BUG-023 | Hồ sơ CRM và tài khoản | Cao | Đã đóng | Backend / Identity | Xác minh tại quầy và cấp mã dùng một lần. MySQL xác nhận giữ hồ sơ gốc, gói và giao dịch, thu hồi hai JWT khi đổi hồ sơ và giữ nguyên hồ sơ có nghiệp vụ khi liên kết bị từ chối. Playwright xác nhận thông báo và đăng nhập lại. |
| BUG-024 | Phạm vi đọc quyền STAFF | Trung bình | Đã đóng | Backend / Identity | MockMvc tái hiện MANAGER đọc được quyền của tài khoản đồng thời có STAFF và MEMBER. Kiểm lại sau sửa trả 404, tài khoản STAFF kiêm TRAINER vẫn được xem. |

Baseline giai đoạn 1 bắt đầu với worktree chỉ có metadata Git. Bảng sẽ được cập nhật khi QA có bằng chứng về sai lệch trong thiết kế, mã nguồn hoặc hành vi chạy thực tế. Kết quả khám phá môi trường được ghi tại [Báo cáo kiểm thử](TEST_REPORT.md).

## Trở ngại môi trường ở mốc kiểm kê

Các điều kiện ENV-01 đến ENV-03 đã được xử lý cho lần chạy thử bằng công cụ trong thư mục tạm. MySQL chạy bằng binary 8.4.11. Khởi tạo bị SIGSEGV trong sandbox, sau đó khởi tạo thành công trong thư mục dữ liệu tạm mới khi chạy ngoài sandbox có cấp quyền. Máy mục tiêu khác thực hiện cài đặt theo [hướng dẫn](docs/INSTALLATION.md).

| Mã | Bằng chứng | Ảnh hưởng | Phụ trách | Điều kiện gỡ |
|---|---|---|---|---|
| ENV-01 | `java -version` và `javac -version` đều là 21.0.12.1. `/usr/libexec/java_home -V` liệt kê Temurin 21 | Chưa có bằng chứng build và chạy trên JDK 17 | Integration & DevOps | JDK 17 khả dụng, ghi lại phiên bản Java và chạy build bằng JDK 17 |
| ENV-02 | `command -v mvn` không trả về đường dẫn. Worktree tại baseline chưa có Maven Wrapper | Chưa chạy Maven/kiểm thử backend | Integration & DevOps | Maven Wrapper hoặc Maven phù hợp chạy được bằng JDK 17 |
| ENV-03 | `mysql --version` và `mysqld --version` đều báo 5.7.24 từ Anaconda. `lsof` không liệt kê tiến trình nghe TCP 3306 | Chưa có instance MySQL 8 để thử migration, JPA và giao dịch | Database & Integration | Instance MySQL 8.x khả dụng và xác nhận bằng truy vấn phiên bản trên chính DB kiểm thử |

Node.js 26.4.0 và npm 11.17.0 đã có trên PATH. Khả năng cài phụ thuộc và build bằng phiên bản Node đã chọn chỉ được xác nhận sau khi có lockfile và chạy build.

## Ghi nhận và xử lý

Mỗi lỗi mới có mã `BUG-xxx`, commit/nhánh, môi trường, test ID, dữ liệu kiểm thử, thao tác kiểm tra, kết quả mong đợi, kết quả thực tế, mức độ và một người phụ trách. Liên kết log hoặc ảnh đã bỏ thông tin nhạy cảm.

| Mức độ | Tác động |
|---|---|
| Chặn | Không thể khởi động, mất dữ liệu, sai phân quyền dữ liệu, sai số dư/doanh thu hoặc hỏng luồng bắt buộc mà không có cách tiếp tục |
| Cao | Luồng nghiệp vụ quan trọng cho kết quả sai, có đường đi khác để xử lý |
| Trung bình | Chức năng phụ hoặc nhóm màn hình bị ảnh hưởng |
| Thấp | Sai khác trình bày hoặc nội dung ít ảnh hưởng đến thao tác |

Chu trình trạng thái là Mới → Đã xác nhận → Đang sửa → Chờ kiểm thử lại → Đã đóng. QA chạy lại ca trực tiếp và ca hồi quy liên quan trên bản sửa. Nếu vẫn sai, mở lại lỗi và bổ sung bằng chứng. Reviewer kiểm tra lỗi chặn/cao và các luồng liên quan trước khi nghiệm thu.
