# Hướng dẫn tích hợp API FITZONE

[Hợp đồng REST API](../API.md) mô tả endpoint, quyền, dữ liệu và quy tắc của từng module. Tài liệu này cung cấp thứ tự gọi API để frontend, backend và QA đối chiếu khi triển khai. Các request và response là ví dụ hợp đồng, chưa phải dữ liệu thu được từ hệ thống đang chạy.

## Danh sách có phân trang

```http
GET /api/v1/members?q=FIT&status=ACTIVE&page=1&pageSize=20&sortBy=fullName&sortOrder=asc
Authorization: Bearer <access-token>
```

```json
{
  "data": [
    {
      "id": "42",
      "code": "FIT000042",
      "fullName": "Hội viên trình diễn",
      "registeredOn": "2026-12-12",
      "status": "ACTIVE"
    }
  ],
  "pagination": {"page": 1, "pageSize": 20, "totalItems": 1, "totalPages": 1}
}
```

## Hóa đơn và thu tiền tại quầy

```http
POST /api/v1/invoices/81/payments
Authorization: Bearer <access-token>
Content-Type: application/json
Idempotency-Key: demo-quay-giao-dich-81
```

```json
{
  "amountVnd": "85000",
  "method": "CASH"
}
```

```json
{
  "data": {
    "id": "92",
    "invoiceId": "81",
    "amountVnd": "85000",
    "method": "CASH",
    "status": "CONFIRMED",
    "confirmedAt": "2026-12-12T03:15:00Z",
    "invoiceStatus": "PAID",
    "balanceVnd": "0"
  }
}
```

Frontend tạo khóa cho mỗi lần xác nhận thanh toán, tái sử dụng khóa khi gửi lại cùng nội dung sau lỗi mạng và lấy trạng thái hóa đơn để đối soát. Hội viên có thể theo dõi hóa đơn chờ thanh toán trên cổng hội viên. Quản trị viên và quản lý có thể xác nhận tại quầy. Nhân viên quầy cần quyền `PAYMENTS_CONFIRM`. Khi gửi lại khóa hợp lệ, ID và nội dung giao dịch giữ nguyên; số dư và trạng thái hóa đơn là giá trị hiện tại.

## Lỗi nghiệp vụ và hiển thị

```json
{
  "error": {
    "code": "CAPACITY_EXCEEDED",
    "message": "Lớp đã hết chỗ.",
    "fields": {},
    "requestId": "demo-request-01"
  }
}
```

UI hiển thị `error.message` trên màn hình và ánh xạ `error.fields` vào biểu mẫu. Khi gặp 401 do hết phiên, chuyển về đăng nhập và giữ đường dẫn quay lại trong phạm vi ứng dụng. Với 403, hiển thị trang từ chối quyền. Khi tạo lịch gặp 409, tải lại số chỗ hoặc khoảng trống. Nếu tạo thanh toán gặp lỗi kết nối, giữ nguyên khóa của lần gửi và kiểm tra trạng thái trước khi tạo lần xác nhận mới.

## Luồng tích hợp và kết quả cần kiểm tra

| Luồng | Chuỗi API | Kết quả kỳ vọng |
|---|---|---|
| Hội viên và check-in | `POST /members` → `POST /members/{id}/memberships` → `POST /invoices/{id}/payments` → `POST /checkins` | Quyền gói được cấp khi tất toán. Check-in trong thời gian hợp lệ lưu đúng lượt. |
| Yoga | Hội viên `POST /auth/login` → `GET /classes?type=YOGA` → `POST /classes/{id}/bookings`, sau đó PT phụ trách `POST /class-bookings/{id}/attendance` | Số chỗ cập nhật và điểm danh vào đúng lớp. |
| PT | Tất toán gói PT → `GET /trainers/{id}/availability` → `POST /pt-sessions` → `POST /pt-sessions/{id}/attendance` | Đặt lịch giữ một suất. Hoàn thành trừ một buổi kể cả khi request lặp. |
| Đặt món | `GET /food-items` → `POST /food-orders` → quầy `POST /invoices/{id}/payments` → `POST /food-orders/{id}/status-transitions` | Món, đơn giá và dinh dưỡng được lưu trong đơn. Trừ tồn nếu theo dõi kho. Trạng thái chuyển đúng thứ tự. |
| Kho và POS | `POST /inventory-transactions` → `POST /pos-orders` → `POST /invoices/{id}/payments` → `GET /reports/revenue` | Nhập kho tăng tồn. Thu tiền giảm tồn, cập nhật báo cáo đúng một giao dịch. |
| Công nợ | Hóa đơn gói → `POST /invoices/{id}/payments` với số tiền một phần → `GET /debts` → thu phần còn lại → `GET /reports/revenue` | Công nợ bằng số dư, sau khi trả hết gói được kích hoạt. Doanh thu phản ánh từng giao dịch xác nhận. |
| Thiết bị | `POST /equipment/{id}/fault-reports` → `POST /equipment/{id}/maintenance-records` → `POST /maintenance-records/{id}/completions` | Lưu lịch sử hỏng/sửa cùng chi phí và trạng thái mới. |

Các luồng trên là kịch bản nghiệm thu theo thiết kế. Bằng chứng chạy thực tế sẽ được ghi trong [báo cáo kiểm thử](../TEST_REPORT.md).
