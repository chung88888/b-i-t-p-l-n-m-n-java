# Ma trận kiểm thử và tiêu chí nghiệm thu FITZONE

Đây là ma trận tiêu chí. Xem [báo cáo kiểm thử](../TEST_REPORT.md) để biết ca đã chạy và bằng chứng. Mỗi ID dùng để liên kết phương thức test, kết quả API, ảnh trình duyệt hoặc lỗi tương ứng.

## Cách triển khai kiểm thử

- Dùng JUnit và Mockito cho quy tắc tính tiền, thời gian, công nợ, quyền, chuyển trạng thái và dinh dưỡng. Dùng đồng hồ cố định cho các trường hợp hết hạn, ngày địa phương và khoảng lọc.
- Dùng Spring Boot Test trên MySQL 8 với schema kiểm thử riêng, chạy migration như môi trường demo. Chuẩn bị dữ liệu từng ca, dọn dữ liệu trong schema kiểm thử và xác nhận hậu điều kiện qua API hoặc truy vấn đọc. Dùng các giao dịch/kết nối thật tách biệt cho ca đồng thời.
- Dùng Playwright với ứng dụng React, API Spring Boot và MySQL thật cho 7 luồng bắt buộc. Kiểm tra trạng thái cuối ở hệ thống, lưu ảnh và log khi kiểm thử lỗi. Dữ liệu nghiệp vụ UI lấy từ API.
- Thêm kiểm thử cho quy tắc mới và ca hồi quy cho lỗi đã xác nhận. Kiểm tra liên quan sau mỗi bản sửa. Chạy cả bộ khi thay đổi hợp đồng, schema, tính tiền, xác thực hoặc chính sách quyền.
- Mỗi ca ghi một trạng thái trong Đạt, Không đạt, Bị chặn hoặc Chưa chạy. Đạt cần bằng chứng chạy cùng kết quả mong đợi. Bị chặn cần điều kiện gỡ.

## Bảy luồng nghiệp vụ bắt buộc

| ID | Thao tác | Điều kiện đạt |
|---|---|---|
| E2E-01 | Nhân viên tạo hội viên → đăng ký gói Gym → xác nhận thanh toán → check-in mã và QR mô phỏng | Tra lại hội viên sau khi tải lại. Gói hợp lệ theo ngưỡng thời gian. Giao dịch thanh toán thành công được ghi đúng một lần. Check-in lưu thời điểm và kết quả |
| E2E-02 | Hội viên đăng nhập → chọn lớp Yoga → đăng ký → PT phụ trách điểm danh | Quyền dịch vụ được kiểm tra. Hội viên thấy lịch và trạng thái điểm danh của mình. Số chỗ và bản ghi đăng ký nhất quán |
| E2E-03 | Đăng ký và thanh toán gói PT → đặt lịch trong khung trống → PT phụ trách hoàn thành buổi | Lịch nhìn thấy ở cả hai vai trò. Số buổi còn lại giảm đúng một đơn vị. Gọi hoàn thành lặp lại giữ số buổi và số ca dạy nhất quán |
| E2E-04 | Hội viên tìm món → sửa giỏ → chọn giờ lấy → gửi đơn → quầy xác nhận thanh toán và chuyển trạng thái | Tiền và tổng dinh dưỡng khớp số lượng. Đơn đi qua các trạng thái hợp lệ. Tồn kho và doanh thu thay đổi đúng một lần tại mốc đã định trong hợp đồng. Hội viên thấy trạng thái và lịch sử |
| E2E-05 | Nhập sản phẩm → kiểm tra tồn → bán qua POS → thanh toán → xem hóa đơn và báo cáo | Nhập/xuất có lịch sử. Tồn cuối bằng tồn đầu cộng nhập trừ bán. Hóa đơn khớp tiền đã thu. Doanh thu bán lẻ khớp giao dịch và bộ lọc ngày |
| E2E-06 | Tạo khoản phải thu cho gói Gym hoặc PT → ghi nhận thanh toán từng phần → xem số dư và báo cáo | Chỉ khoản đã xác nhận xuất hiện trong doanh thu. Dư nợ giảm đúng số tiền xác nhận. Gửi lại xác nhận giữ nguyên số tiền đã thu, số dư và doanh thu |
| E2E-07 | Ghi nhận thiết bị hỏng → tạo lịch bảo trì → hoàn thành sửa chữa | Thiết bị đổi trạng thái đúng sau khi sửa. Lịch sử, chi phí, ngày bảo trì tiếp theo và cảnh báo được cập nhật theo quy tắc |

## Kiểm thử hợp đồng, dữ liệu và phân quyền

| ID | Phạm vi | Điều kiện đạt |
|---|---|---|
| API-01 | Tạo, đọc, cập nhật và xóa hoặc lưu trữ cho tài nguyên quản lý | HTTP status, payload, quan hệ và quyền đúng với tài liệu API. Dữ liệu liên quan được giữ hoặc từ chối xóa theo quy tắc |
| API-02 | Tìm kiếm theo mã, tên có dấu và số điện thoại, lọc trạng thái, phân trang và sắp xếp | Bộ lọc kết hợp phù hợp. Kết quả cùng khóa sắp xếp có thứ tự ổn định. Trang rỗng có cấu trúc hợp lệ |
| API-03 | Trường thiếu, enum không hợp lệ, giá âm, số lượng sai, ngày đảo và mã trùng | Phản hồi lỗi nhất quán, gắn trường khi có thể. DB giữ dữ liệu đúng và không trả thông tin lỗi nội bộ |
| DB-01 | Migration trên MySQL 8 trống, khởi động lại và nạp dữ liệu demo | Khóa chính, khóa ngoại, unique/index và timestamp đúng. Hibernate xác thực schema. Dữ liệu demo có thể nạp theo hướng dẫn |
| DB-02 | Vi phạm khóa ngoại, khóa duy nhất, xóa bản ghi đã có lịch sử | Cơ sở dữ liệu hoặc lớp nghiệp vụ từ chối. Hóa đơn, giao dịch và lịch sử vẫn truy xuất được |
| DB-03 | Dừng và khởi động lại ứng dụng | Hồ sơ, lịch, đơn và giao dịch còn nguyên qua API. UI tải lại từ API |
| AUTH-01 | Đăng ký, đăng nhập, đăng xuất, đổi và quên mật khẩu | Vai trò đăng ký hội viên đúng. BCrypt được xác minh bằng cấu hình/test. Mật khẩu cũ, mã đặt lại đã dùng và phiên đã thu hồi bị từ chối. Phản hồi khôi phục đúng với chế độ nội bộ hoặc email đã cấu hình |
| AUTH-02 | Hết hạn JWT, thiếu phiên hợp lệ, tài khoản bị khóa hoặc đổi quyền | Endpoint yêu cầu xác thực trả mã theo hợp đồng. Quyền mới và thu hồi phiên áp dụng đúng thời điểm quy định |
| AUTH-03 | Ma trận ADMIN, MANAGER, STAFF, TRAINER, MEMBER | Đăng nhập bằng tài khoản kiểm thử được cấp. Mỗi endpoint có ca quyền được phép và ca từ chối. So sánh hai STAFF có phân quyền tác vụ khác nhau. Chỉ ADMIN cấp và thu hồi grant. Đổi quyền làm phiên cũ mất hiệu lực |
| AUTH-04 | Ràng buộc sở hữu và phân công | Hội viên chỉ đọc/sửa tài nguyên thuộc mình, PT chỉ quản lý lịch và tài nguyên được phân công. Kiểm tra các loại dữ liệu hồ sơ, sức khỏe, lịch, hóa đơn và đơn hàng |
| AUTH-05 | Cấu hình và dữ liệu nhạy cảm | Kiểm tra mã nguồn, log và bản build. Biến cấu hình thật, token, mật khẩu và hash chỉ xuất hiện ở nơi được phép. DB lưu mã hóa cho payload InBody và ghi chú sức khỏe, audit không lưu giá trị giải mã. Chính sách CORS và cookie khớp kiến trúc đã duyệt |
| TX-01 | Hai hội viên tranh chỗ cuối cùng của lớp | Một lượt thành công. Số người đặt không vượt sức chứa. Danh sách và DB nhất quán |
| TX-02 | Hai yêu cầu chồng thời gian liên quan cùng thành viên, PT hoặc phòng | Mỗi tài nguyên chỉ nhận một lịch xung đột. Hai lịch kề biên được xử lý theo quy ước thời gian |
| TX-03 | Hai lần thanh toán hoặc gửi lại một yêu cầu có cùng khóa | Kết quả và mã giao dịch đúng hợp đồng. Một lần ghi nhận doanh thu và tác động kho/công nợ. Sau một khoản thu khác, gửi lại khoản cũ giữ ID giao dịch và trả số dư hiện tại. Dữ liệu khác cùng khóa trả xung đột |
| TX-04 | Hai giao dịch cùng yêu cầu đơn vị tồn cuối, hoặc lỗi giữa các bước giao dịch | Kho không âm. Lỗi có kiểm soát trả về trạng thái nhất quán. Kiểm tra kho, hóa đơn, khoản thanh toán, đơn, doanh thu và công nợ sau rollback |
| TX-05 | Hai lần hoàn thành cùng buổi PT hoặc cùng hành động thanh toán gói | Chỉ một lần trừ buổi, cộng ca/hoa hồng hoặc kích hoạt gói |
| TX-06 | Thanh toán đồng thời từ hai chứng từ tác động cùng tài nguyên, kể cả chứng từ gói đang thay đổi và đơn có thứ tự dòng khác nhau | Xác nhận thứ tự khóa đã thống nhất. Sau khi cả hai yêu cầu kết thúc, đối chiếu số tồn, số dư và trạng thái với giao dịch đã commit |

## Kiểm thử nghiệp vụ bổ sung

| ID | Phạm vi | Điều kiện đạt |
|---|---|---|
| CRM-01 | Hồ sơ, ảnh, ghi chú, dữ liệu InBody/tình trạng sức khỏe, lịch sử | Biểu mẫu kiểm tra dữ liệu. Tab gói, thanh toán, check-in, lịch, chỉ số cơ thể và đơn đồ ăn đúng hội viên |
| MEM-01 | Gói mới, gia hạn, nâng cấp, bảo lưu, chuyển nhượng, gói PT | Ngày và số buổi tuân theo quy tắc. Gói đã dùng giữ lịch sử thay đổi, thanh toán và chủ sở hữu tại thời điểm phát sinh |
| ACCESS-01 | Mã/QR hợp lệ, QR hết hạn hoặc dùng lại, hội viên vô hiệu hóa, gói hết hạn, chưa thanh toán, bảo lưu và ngoài khung giờ | Hệ thống trả nguyên nhân và không thêm check-in thành công cho ca từ chối. Biên thời gian và khung giờ khớp giờ địa phương |
| SCHED-01 | Ca làm PT, phòng, lớp Gym/Yoga/Zumba/Boxing, đặt, hủy, hoàn thành, điểm danh | Lịch đủ thông tin. Không có đặt sai quyền dịch vụ, ngoài giờ rảnh hoặc vượt sức chứa. Lịch sử lịch đã phát sinh được bảo toàn |
| INV-01 | Danh mục, nhà cung cấp, giá, hạn dùng, ngưỡng tồn, nhập xuất và POS | Tồn, tồn thấp và thông tin lô/hạn dùng theo chính sách đã chốt. Giá lịch sử đúng tại thời điểm mua |
| FOOD-01 | Danh mục, bộ lọc calories, chi tiết món, giỏ, trạng thái còn món và nhận hàng | Lọc đúng biên. Tổng do backend tính từ giá và lượng hợp lệ. Các giá trị calories, protein, carbohydrate và fat hiển thị dưới dạng dữ liệu tham khảo |
| FOOD-02 | Chuỗi trạng thái hợp lệ, hủy, chuyển trạng thái sai thứ tự và món đã có đơn | Trạng thái và điều kiện được xác thực ở backend. Thay đổi giá món giữ lịch sử đơn. Tác động thanh toán/tồn kho đúng chính sách hủy |
| FIN-01 | Đối chiếu báo cáo theo ngày/tháng/năm, gói/PT/bán lẻ/đồ ăn, báo cáo lương/hoa hồng và xuất Excel hoặc PDF | Cộng dòng đã thanh toán thành công theo nhóm, đối chiếu với hóa đơn/khoản thu. Kiểm tra thanh toán một phần, qua nửa đêm giờ Việt Nam, khoảng rỗng, hạn chế quyền và khả năng mở tệp xuất |
| DASH-01 | KPI, biểu đồ 7 ngày, 12 tháng, hội viên mới, cơ cấu doanh thu, sản phẩm/món bán nhiều, thời gian lọc | Số liệu khớp dữ liệu API và thay đổi sau giao dịch. Kiểm tra hội viên còn hạn/hết hạn/sắp hết hạn, PT, lớp, đơn, kho thấp và đơn ăn chờ |
| EQUIP-01 | Thiết bị, bảo trì nhiều lần, trạng thái, đến hạn và chi phí | Xem được cả lịch và lịch sử. Thay đổi thiết bị hoặc bảo trì phản ánh đúng trên dữ liệu và cảnh báo |
| STAFF-01 | Danh sách nhân viên, gán vai trò/quyền, khóa tài khoản và audit | Các chuyển đổi quản trị tuân theo quyền và phạm vi. Phiên của tài khoản khóa mất hiệu lực theo hợp đồng. Audit có tác nhân, thời điểm và hành động |
| CONFIG-01 | Cài đặt ngưỡng nhắc, giờ sử dụng và quyền sửa cấu hình | Giá trị mặc định, cấu hình đã lưu và biên thời gian nhất quán sau khởi động lại. Thay đổi theo quyền, phản ánh trên check-in/thông báo tương ứng |
| NOTIF-01 | Sắp hết hạn, hết hạn, sinh nhật, sắp tới giờ tập, đơn xác nhận/hoàn tất, bảo trì, kho thấp | Thông báo nội bộ đến đúng người/nhóm quyền, xem được trạng thái đã đọc. Tác vụ định kỳ chạy lại không tạo thông báo trùng cho cùng điều kiện. Kênh ngoài phản ánh cấu hình thực tế |

## Trình duyệt và bàn giao

| ID | Phạm vi | Điều kiện đạt |
|---|---|---|
| UI-01 | Điều hướng theo vai trò, 403/404, URL trực tiếp và đăng xuất | Sidebar và trang tương ứng vai trò. Điều hướng trực tiếp/chuyển trang có phản hồi đúng. Đăng xuất xóa trạng thái phiên |
| UI-02 | Quản trị, cổng hội viên và thực đơn trên 390×844, 768×1024, 1280×800 và 1440×900 | Trang không tràn ngang. Bảng rộng cuộn bên trong vùng bảng. Giỏ món, lịch, modal và điều hướng dùng được bằng cảm ứng và bàn phím |
| UI-03 | Biểu mẫu, toast, tải, rỗng, lỗi API, retry và xác nhận xóa | Mỗi nút có hành vi, thông tin lỗi rõ, trạng thái gửi ngăn nhấp lặp. Chuyển focus phù hợp khi mở/đóng modal. Không có lỗi JavaScript ngoài các trường hợp lỗi được chủ ý kiểm thử |
| BUILD-01 | Checkout sạch, Java 17, Maven, Node đã chọn | `./mvnw verify` hoặc lệnh Maven được ghi trong hướng dẫn, `npm ci`, `npm run build` chạy thành công. Ghi lại mã thoát và phiên bản |
| PKG-01 | JAR, frontend dist, SQL, cấu hình ví dụ, năm vai trò demo | Chạy JAR với DB mới, build và phục vụ frontend theo README. Đăng nhập được từng vai trò. Cấu hình demo tách khỏi môi trường thật |
| DOC-01 | Word/PDF, README, hướng dẫn sử dụng, đặc tả, API, ERD và báo cáo | Mở được tài liệu và đối chiếu với sản phẩm thật. Có ảnh thật, sơ đồ, hướng dẫn demo và bảo vệ. Thông tin sinh viên và giảng viên chưa cung cấp được để trống |

Nghiệm thu cần bằng chứng build hai phía, chạy bằng MySQL 8, 7 luồng bắt buộc, quyền và kiểm tra giao dịch, UI responsive, dữ liệu và 5 tài khoản demo, tài liệu và đánh giá độc lập. QA kiểm tra toàn bộ ca bắt buộc, cập nhật [sổ lỗi](../BUGS.md) và chuyển bằng chứng cho Reviewer.
