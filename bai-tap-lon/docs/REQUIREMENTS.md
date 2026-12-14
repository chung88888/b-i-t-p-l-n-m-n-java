# Đặc tả yêu cầu FITZONE

## Đối tượng và mục tiêu

- ADMIN quản trị hệ thống, phân vai và cài đặt.
- MANAGER quản lý vận hành, nhân viên, hội viên, báo cáo.
- STAFF làm nghiệp vụ quầy theo quyền được cấp.
- TRAINER xem lịch được giao, điểm danh lớp và hoàn thành buổi PT của mình.
- MEMBER tự đăng ký, xem hồ sơ/gói của mình, đặt lịch/lớp và mua đồ ăn.

```mermaid
flowchart LR
  M["Hội viên"] --> U1(["Đăng ký, hồ sơ, gói tập"])
  M --> U2(["Đặt lịch/lớp và hủy"])
  M --> U3(["Chọn món và theo dõi đơn"])
  M --> U4(["Xem mã QR, lịch sử và thông báo"])
  S["Nhân viên"] --> U1
  S --> U5(["Check-in, kho, POS, xử lý món và thanh toán"])
  T["Huấn luyện viên"] --> U6(["Xem lịch, điểm danh, hoàn thành PT"])
  G["Quản lý"] --> U7(["Quản lý vận hành, thiết bị, nhân viên và báo cáo"])
  A["Quản trị"] --> U8(["Phân quyền và cài đặt"])
  A --> U7
```

## Danh mục chức năng

| Nhóm | Phạm vi theo đề bài | Nhiệm vụ |
|---|---|---|
| Tài khoản và vận hành | Đăng nhập/đăng xuất, đăng ký, đổi/quên mật khẩu, 403/404, CRUD nhân viên và quyền, cấu hình | F01–F04, U01, U05 |
| CRM | CRUD hồ sơ, mã/tên/điện thoại, avatar, phân trang, lọc, sức khỏe/InBody và các tab lịch sử | C01, U02 |
| Gói tập | Gym/Yoga/Combo/PT, kích hoạt/gia hạn/nâng cấp/bảo lưu/chuyển nhượng, thời hạn, lượt, công nợ và lịch sử | C02–C03, P01, U02 |
| Booking và ra vào | PT, lịch rảnh, phòng, lớp Yoga/Gym/Zumba/Boxing, chỗ trống/trùng lịch, hủy, điểm danh, QR/mã, lịch sử | C04–C06, U02 |
| POS và kho | Sản phẩm, nhà cung cấp, nhóm, giá, hạn dùng, nhập/xuất, lịch sử, cảnh báo, giỏ POS và hóa đơn | M01–M02, P01, U03 |
| Món và dinh dưỡng | Thực đơn, bộ lọc mục đích/bữa/ngưỡng calo, ảnh và chi tiết, giỏ, macros, giờ nhận, đơn và trạng thái, quản trị quầy | M03–M04, P01, U03 |
| Tài chính và dashboard | Bốn nguồn doanh thu, công nợ, hóa đơn, thời gian, tỷ lệ gia hạn, top món/sản phẩm, lương/hoa hồng mô phỏng, xuất Excel, cảnh báo | P01–P02, U04 |
| Thiết bị | Tài sản, lỗi, lịch bảo trì, ngày tiếp theo, chi phí và lịch sử | E01, U03 |
| Thông báo | Hạn gói, sinh nhật, lịch, trạng thái đơn, thiết bị và tồn kho. Hiển thị trong ứng dụng. | N01, U03 |
| Bàn giao | Build, JAR, SQL/schema và dữ liệu mẫu, hướng dẫn cài đặt/sử dụng/bảo vệ, báo cáo và tài khoản demo | Q01–Q02, R01 |

## Yêu cầu phi chức năng

- Giao diện tiếng Việt, responsive cho desktop/tablet/mobile và trạng thái chờ, trống, lỗi ở các màn hình truy cập dữ liệu.
- Phân quyền phía máy chủ, giới hạn hồ sơ theo người dùng và công việc, audit thao tác thay đổi và bảo vệ bí mật. Chỉ người được cấp quyền mới xem chỉ số sức khỏe. Nội dung dinh dưỡng ghi là dữ liệu tham khảo.
- Dữ liệu quan trọng ghi qua transaction MySQL. Dùng index cho lọc, sắp xếp và quan hệ. Bảng dài phân trang. Giữ lịch sử khi dữ liệu liên quan được vô hiệu hóa.
- Java 17 chịu trách nhiệm nghiệp vụ. React hiển thị và gọi REST. Dashboard lấy số liệu từ dữ liệu đã phát sinh.
- Ca nghiệm thu và cách lưu bằng chứng nằm ở [TEST_REPORT.md](../TEST_REPORT.md). Chi tiết kỹ thuật ở [kiến trúc](../ARCHITECTURE.md), [dữ liệu](../DATABASE.md) và [API](../API.md).
