# Thiết kế giao diện FITZONE

## Hệ thống thiết kế

| Thành phần | Quy chuẩn |
|---|---|
| Màu | Navy `#111B31` cho khung điều hướng. Nền `#F4F7FB`, khối nội dung `#FFFFFF`, chữ chính `#111827`, hành động `#1D4ED8`. Dấu điểm nhấn cam `#C2410C` trên nền sáng và cam sáng trên navy. |
| Chữ | Inter có glyph tiếng Việt và font hệ thống dự phòng. Nội dung chuẩn 14–16px. Tiêu đề màn hình 32–44px, có khoảng thở và phân cấp rõ. |
| Khoảng cách | Thang 4, 8, 12, 16, 24, 32, 48px. Viền 1px nhẹ, bo góc 8px ở điều khiển và 12–16px ở khối. |
| Điều khiển | Nhãn bên trên trường, focus ring rõ, trạng thái lỗi đi kèm câu hướng dẫn. Biểu mẫu dùng autocomplete phù hợp và phím Enter. Nút chính tối thiểu cao 44px. |
| Phản hồi | Thao tác gửi hiển thị nội dung đang xử lý. Lỗi mạng có thể gửi lại. Lỗi dữ liệu hiển thị gần ô nhập nếu máy chủ cung cấp tên trường. Lỗi quyền có trang riêng. |
| Đồ họa | Icon Lucide, đồng bộ nét. Ảnh phòng tập đặt ở vùng đăng nhập, không cản trở đọc biểu mẫu. Các số liệu vận hành chỉ hiển thị khi API tương ứng được triển khai. |

Desktop đặt hình ảnh và thông điệp thương hiệu bên trái, biểu mẫu bên phải. Mobile ưu tiên biểu mẫu đăng nhập và đăng ký, nút đủ vùng chạm, giữ thương hiệu ở đầu trang. Trong ứng dụng, desktop có sidebar, mobile gom điều hướng vào thanh trên. Nội dung có giới hạn chiều rộng để tránh dòng chữ quá dài.

## Bản đồ màn hình

| Khu vực | Đường dẫn | Dữ liệu và thao tác |
|---|---|---|
| Xác thực | `/dang-nhap`, `/dang-ky` | Gửi API login/register. Khi đăng ký thành công, chuyển đến đăng nhập. |
| Khôi phục | `/quen-mat-khau`, `/dat-lai-mat-khau` | Gửi yêu cầu, nhận mã tại quầy sau xác minh, đổi mật khẩu bằng mã dùng một lần. |
| Hội viên | `/hoi-vien` | Đọc tổng quan từ `/dashboard/member`. Có lối tắt đến lịch tập, gói, check-in và đơn món. |
| Huấn luyện viên | `/huan-luyen-vien` | Thẻ hồ sơ xác thực đọc bằng `/auth/me`, điều hướng đến lịch và lớp phụ trách. |
| Quản trị và vận hành | `/quan-tri` | Đọc `/dashboard`, điều hướng tới CRM, lịch, bán hàng và báo cáo theo quyền. |
| Khôi phục tại quầy | `/quan-tri/yeu-cau-mat-khau` | ADMIN hoặc MANAGER trong phạm vi được giao xem yêu cầu và cấp mã tại quầy. |
| Bảo mật cá nhân | `/doi-mat-khau` | Đổi mật khẩu, quay lại màn hình đăng nhập sau cập nhật thành công. |
| Trạng thái route | `/403` và đường dẫn không khớp | Quay về khu vực được cấp quyền hoặc đăng nhập. |

Quyền tại giao diện dùng để dẫn người dùng đến khu vực phù hợp. API kiểm tra quyền khi thực hiện hành động. JWT chỉ tồn tại trong bộ nhớ trình duyệt và được xóa sau khi đăng xuất. Mở lại hoặc tải lại tab cần đăng nhập vì chưa có cơ chế khôi phục phiên.

## Mẫu mở rộng

- Danh sách vận hành dùng bảng với bộ lọc, phân trang và trạng thái trống. Bảng rộng có vùng cuộn riêng trên điện thoại.
- Form sửa dữ liệu mở trong luồng trang hoặc modal. Hành động có hệ quả nghiệp vụ dùng hộp thoại xác nhận ghi rõ hành động.
- Lịch tuần desktop dùng lưới giờ. Mobile chuyển sang danh sách theo ngày, vẫn phân biệt lịch đã đặt qua nhãn.
- Thực đơn dùng card ảnh, giá, thông tin dinh dưỡng và nút thêm. Giỏ ở cột cạnh danh sách trên màn hình rộng. Nút giỏ dưới màn hình điện thoại chuyển đến phần đặt món.
- Dashboard dùng Recharts và chỉ hiển thị số liệu trả về từ API. Trạng thái chưa có dữ liệu khác với lỗi truy vấn.

Ảnh đăng nhập do Danielle Cerullo chụp, phân phối theo giấy phép Unsplash. [Nguồn ảnh](https://unsplash.com/photos/woman-standing-surrounded-by-exercise-equipment-CQfNt66ttZM)

## Giao diện Giai đoạn 5

- Quầy có danh mục và nhập/xuất theo lô, POS cùng giỏ hàng, hóa đơn, đơn món và menu quản trị.
- Thực đơn hội viên dùng danh sách ảnh, bộ lọc, chi tiết dinh dưỡng và giỏ nhận món. Ảnh minh họa của chín món demo được tạo cho FITZONE. Ảnh riêng trong dữ liệu món được ưu tiên khi có cấu hình.
- Trang thiết bị liệt kê trạng thái, đến hạn, lịch sử, thao tác báo hỏng và bảo trì theo vai trò.
- Tổng quan và báo cáo trình bày số liệu API. Dashboard dùng biểu đồ Recharts và tệp Excel xuất từ backend. Tài chính có tab hóa đơn, khoản đã thu và công nợ. Hộp thư thông báo tách theo tài khoản.

## Giao diện Giai đoạn 6

- Dashboard mở sau đăng nhập khu vực vận hành. Thẻ hiện trạng, cảnh báo và lối tắt theo quyền. Bộ lọc ngày lưu trong URL và áp dụng cho phần phân tích. Người dùng bàn phím có thể mở bảng số liệu cho biểu đồ.
- Tổng quan hội viên nhóm gói hiện tại, lịch sắp tới, check-in, khoản cần thanh toán, thông báo và đơn món. Mỗi khối dẫn tới màn hình thao tác liên quan.
- Giỏ món giữ số lượng trong phiên qua các trang. Màn hình xác nhận kiểm tra giờ mở cửa của CLB và hiển thị tổng tiền, calories, protein, carbohydrate và chất béo. Lịch sử đơn hiển thị tiến trình theo trạng thái API.
- Từ 980 px trở xuống, thanh đầu trang mở menu dạng hộp thoại. Phím Escape đóng và trả tiêu điểm về nút **Menu**. Chọn liên kết chuyển tiêu điểm đến nội dung mới.
