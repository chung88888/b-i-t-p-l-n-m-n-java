# Sơ đồ quan hệ dữ liệu FITZONE

Sơ đồ ở mức bảng. Xem [thiết kế cơ sở dữ liệu](../DATABASE.md) cho khóa, chỉ mục, trường dữ liệu và quy tắc transaction. Bảng lặp ở nhiều sơ đồ là cùng một bảng vật lý. Đường liền thể hiện quan hệ xác định khóa chính của bảng nối. Đường đứt thể hiện khóa ngoại nằm ngoài khóa chính.

## Danh tính, hội viên và quyền sử dụng

```mermaid
erDiagram
    USERS ||--o{ USER_ROLES : "được cấp"
    ROLES ||--o{ USER_ROLES : "xác định quyền"
    USERS ||--o{ STAFF_TASK_GRANTS : "nhận quyền nghiệp vụ"
    USERS ||..o{ STAFF_TASK_GRANTS : "cấp quyền nghiệp vụ"
    USERS ||..o{ AUTH_SESSIONS : "mở phiên"
    USERS ||..o{ PASSWORD_RESET_TOKENS : "nhận mã đặt lại"
    USERS ||..o{ PASSWORD_RESET_REQUESTS : "yêu cầu đặt lại"
    USERS |o..o{ PASSWORD_RESET_REQUESTS : "xử lý yêu cầu"
    PASSWORD_RESET_REQUESTS ||..o| PASSWORD_RESET_TOKENS : "được cấp mã"
    USERS ||..o| EMPLOYEES : "có hồ sơ nhân viên"
    USERS |o..o| MEMBERS : "liên kết hội viên"
    MEMBERS ||--o| MEMBER_ACCOUNT_LINK_CODES : "nhận mã xác minh"
    USERS |o..o| TRAINERS : "liên kết huấn luyện viên"
    MEMBERS ||..o{ HEALTH_RECORDS : "có lần đo"
    USERS ||..o{ HEALTH_RECORDS : "ghi nhận lần đo"
    TRAINERS ||..o{ TRAINER_ASSIGNMENTS : "nhận phân công"
    MEMBERS ||..o{ TRAINER_ASSIGNMENTS : "được phụ trách"
    MEMBERS ||..o{ MEMBER_MEMBERSHIPS : "đăng ký"
    MEMBERSHIP_PLANS ||..o{ MEMBER_MEMBERSHIPS : "là mẫu gói"
    MEMBERSHIP_PLANS ||--o{ MEMBERSHIP_PLAN_ENTITLEMENTS : "cấp quyền"
    MEMBERSHIP_PLANS ||..o{ MEMBERSHIP_PLAN_ACCESS_HOURS : "giới hạn giờ"
    MEMBER_MEMBERSHIPS |o..o{ MEMBER_MEMBERSHIPS : "là gói kỳ trước"
    MEMBER_MEMBERSHIPS ||..o{ MEMBERSHIP_TRANSACTIONS : "có lịch sử"
    MEMBER_MEMBERSHIPS |o..o{ MEMBERSHIP_TRANSACTIONS : "liên quan gói khác"
    USERS ||..o{ MEMBERSHIP_TRANSACTIONS : "thực hiện thay đổi"
    MEMBER_MEMBERSHIPS ||..o{ MEMBERSHIP_FREEZES : "có giai đoạn bảo lưu"
    MEMBER_MEMBERSHIPS ||..o{ CHECKINS : "cấp quyền vào cửa"
    MEMBERS ||..o{ CHECKINS : "vào phòng tập"
    USERS ||..o{ CHECKINS : "xác nhận vào cửa"
    MEMBERS ||..o{ CHECKIN_CREDENTIALS : "nhận mã mô phỏng"
    CHECKIN_CREDENTIALS |o..o| CHECKINS : "được tiêu thụ"
```

Hồ sơ tạo ở quầy có thể liên kết tài khoản sau. Gói đã đăng ký lưu snapshot quyền, giá và khung giờ để giữ điều kiện đã bán. Lịch sử chuyển nhượng liên kết gói nguồn và gói nhận để truy vết.

## Lịch, phòng, đặt lịch và thiết bị

```mermaid
erDiagram
    TRAINERS ||..o{ TRAINER_SCHEDULES : "có giờ làm việc"
    TRAINERS ||..o{ CLASSES : "phụ trách lớp"
    TRAINERS ||..o{ PT_SESSIONS : "phụ trách buổi PT"
    TRAINERS ||..o{ TRAINER_COMPENSATION_SETTINGS : "có mức lương theo kỳ"
    ROOMS ||..o{ CLASSES : "chứa lớp"
    ROOMS |o..o{ PT_SESSIONS : "chứa buổi PT"
    CLASSES ||..o{ CLASS_BOOKINGS : "nhận đăng ký"
    MEMBERS ||..o{ CLASS_BOOKINGS : "đặt lớp"
    MEMBERS ||..o{ PT_SESSIONS : "đặt PT"
    MEMBER_MEMBERSHIPS ||..o{ CLASS_BOOKINGS : "cấp quyền đặt lớp"
    MEMBER_MEMBERSHIPS ||..o{ PT_SESSIONS : "cấp quyền đặt PT"
    USERS |o..o{ CLASS_BOOKINGS : "điểm danh lớp"
    USERS |o..o{ PT_SESSIONS : "hoàn thành buổi PT"
    ROOMS |o..o{ EQUIPMENT : "bố trí thiết bị"
    EQUIPMENT ||..o{ MAINTENANCE_RECORDS : "có lần bảo trì"
    USERS ||..o{ MAINTENANCE_RECORDS : "tạo lịch bảo trì"
    USERS |o..o{ MAINTENANCE_RECORDS : "hoàn thành bảo trì"
```

Lịch lớp và lịch PT có cùng tài nguyên trainer và phòng. Tầng service khóa các bản ghi tài nguyên và đối chiếu cả hai luồng trước khi ghi lịch.

## Hàng hóa, thực đơn và đơn tại quầy

```mermaid
erDiagram
    CATEGORIES ||..o{ PRODUCTS : "nhóm mặt hàng"
    SUPPLIERS |o..o{ PRODUCTS : "cung cấp mặc định"
    SUPPLIERS |o..o{ INVENTORY_LOTS : "cung cấp lô"
    PRODUCTS ||..o{ INVENTORY_LOTS : "có lô nhập"
    INVENTORY_LOTS ||..o{ INVENTORY_TRANSACTIONS : "có biến động"
    USERS ||..o{ INVENTORY_TRANSACTIONS : "ghi biến động"
    MEMBERS |o..o{ ORDERS : "mua tại quầy"
    USERS ||..o{ ORDERS : "lập đơn POS"
    ORDERS ||..|{ ORDER_DETAILS : "gồm mặt hàng"
    PRODUCTS ||..o{ ORDER_DETAILS : "được bán"
    ORDER_DETAILS |o..o{ INVENTORY_TRANSACTIONS : "xuất từ các lô"
    FOOD_ITEMS ||--o{ FOOD_ITEM_CATEGORIES : "thuộc nhóm"
    FOOD_CATEGORIES ||--o{ FOOD_ITEM_CATEGORIES : "chứa món"
    MEMBERS ||..o{ FOOD_ORDERS : "đặt món"
    USERS ||..o{ FOOD_ORDERS : "tạo đơn đồ ăn"
    FOOD_ORDERS ||..|{ FOOD_ORDER_DETAILS : "gồm món"
    FOOD_ITEMS ||..o{ FOOD_ORDER_DETAILS : "được đặt"
    FOOD_ITEMS ||..o{ FOOD_INVENTORY_TRANSACTIONS : "có biến động"
    USERS ||..o{ FOOD_INVENTORY_TRANSACTIONS : "ghi biến động món"
    FOOD_ORDER_DETAILS |o..o| FOOD_INVENTORY_TRANSACTIONS : "xuất món"
```

Dòng đơn giữ giá tại lúc tạo, dòng đồ ăn giữ cả định lượng dinh dưỡng tham khảo. Đơn tại quầy có thể là giao dịch của khách vãng lai. Đơn đồ ăn gắn hội viên để theo dõi và hiển thị lịch sử riêng.

## Hóa đơn, thanh toán và thông báo

```mermaid
erDiagram
    MEMBERSHIP_TRANSACTIONS |o..o| INVOICES : "phát sinh phí gói"
    ORDERS |o..o| INVOICES : "phát sinh tiền tại quầy"
    FOOD_ORDERS |o..o| INVOICES : "phát sinh tiền món"
    INVOICES ||..o{ PAYMENTS : "nhận thanh toán"
    USERS ||..o{ PAYMENTS : "xác nhận thu tiền"
    INVOICES ||..o| DEBTS : "có khoản phải thu"
    USERS ||..o{ NOTIFICATIONS : "nhận thông báo"
    USERS |o..o{ AUDIT_LOGS : "thực hiện thao tác"
    USERS ||..o{ GYM_SETTINGS : "cập nhật cấu hình"
    USERS ||..o{ CLUB_OPENING_HOURS : "cập nhật giờ mở cửa"
```

Mỗi hóa đơn bắt buộc có đúng một trong ba nguồn. Hóa đơn gói PT và gói thành viên dùng chung quan hệ với lịch sử gói, phân biệt bằng nhóm doanh thu. Chỉ khoản thanh toán xác nhận mới đóng góp vào doanh thu.
