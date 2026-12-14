# Hợp đồng dữ liệu FITZONE

Tài liệu dùng cùng [hợp đồng API](../API.md). API truyền ID dưới dạng chuỗi chữ số, tiền VND dưới dạng chuỗi số nguyên, ngày nghiệp vụ theo ISO `YYYY-MM-DD` và thời điểm theo ISO 8601 UTC. DTO Java dùng `Instant`, `LocalDate` và kiểu Java có độ chính xác phù hợp trước khi serialize. Định nghĩa dưới đây dùng tên kiểu TypeScript để đối chiếu với React.

## Nền tảng và xác thực

| DTO | Trường | Quy tắc |
|---|---|---|
| `ApiResponse<T>` | `data: T` | Áp dụng đầu ra thành công có body. |
| `PageResponse<T>` | `data: T[]`, `pagination: {page, pageSize, totalItems, totalPages}` | Trang bắt đầu từ 1. |
| `ErrorResponse` | `error: {code, message, fields, requestId}` | `fields: Record<string, string[]>`; request ID liên kết log. |
| `RegisterRequest` | `fullName, email, phone, password` | Tên tối đa 180 ký tự. Email tối đa 254 ký tự, chuẩn hóa chữ thường. Số điện thoại 8–15 chữ số, cho phép dấu cộng đầu chuỗi. Mật khẩu từ 8 ký tự và tối đa 72 byte UTF-8. Chỉ cấp vai trò MEMBER. |
| `LoginRequest` | `email, password` | Trả cùng lỗi cho email chưa tồn tại, mật khẩu sai và tài khoản bị vô hiệu hóa. |
| `PasswordChangeRequest` | `currentPassword, newPassword` | Mật khẩu mới áp dụng cùng chính sách như đăng ký. Thu hồi tất cả phiên khi đổi thành công. |
| `UserSummary` | `id, email, fullName, roles, memberId, trainerId, permissions` | `roles` và `permissions` là mảng; `memberId` và `trainerId` là ID hoặc `null`. `permissions` chứa quyền tác vụ cấp riêng cho STAFF. |
| `ResetRequest` | `email` | Luôn trả 202 với cùng thông báo cho địa chỉ hợp lệ về cú pháp. Quầy tra cứu yêu cầu và xác minh danh tính. |
| `ResetCompletion` | `resetToken, newPassword` | Token 43 ký tự base64url, dùng đúng một lần. Mật khẩu áp dụng quy tắc đăng ký. |
| `ResetGrant` | `resetToken, expiresAt` | Nhân sự có quyền nhận mã một lần tại quầy. Mã hết hạn trong 10 phút. |
| `TokenResponse` | `accessToken, expiresAt, user` | JWT bearer hữu hạn, `user: UserSummary`. Lưu trong bộ nhớ phiên phía UI, yêu cầu đăng nhập lại sau khi hết hạn. |

`Authorization` mang bearer token. Phiên bị thu hồi tại backend bằng bản ghi MySQL. Mỗi request kiểm tra chữ ký, issuer, audience, thời điểm, tài khoản và phiên. Quyền lấy từ dữ liệu hiện tại. JWT dùng thời hạn mặc định 20 phút. HTTP 429 với mã `RATE_LIMITED` khi vượt giới hạn thử theo cửa sổ 60 giây của ứng dụng một instance. Ngoại lệ 401 của tầng xác thực có mã `UNAUTHORIZED`, đăng nhập sai trả `INVALID_CREDENTIALS`. Tham khảo [Spring Security OAuth2 Resource Server JWT](https://docs.spring.io/spring-security/reference/6.5/servlet/oauth2/resource-server/jwt.html).

## Nhóm dữ liệu nghiệp vụ

| Nhóm | Kiểu đầu vào và trường trọng yếu | Kiểu đầu ra và trường trọng yếu |
|---|---|---|
| Hội viên | `MemberWrite` gồm `fullName, birthDate, gender, phone, email, address, avatarUrl, notes`. `HealthRecordWrite` gồm `measuredAt, heightCm, weightKg, bodyFatPercent, muscleMassKg, healthNotes, healthStatus`. | `MemberSummary` thêm `id, code, registeredOn, status`. `HealthRecord` trả các trường phù hợp quyền của tác nhân. |
| Gói tập | `PlanWrite` gồm `code, name, description, serviceCodes, durationValue, durationUnit, ptSessions, priceVnd, accessWindows, isActive`. `MembershipPurchase` gồm `planId, requestedStartOn`. | `Membership` gồm `id, memberId, planId, status, startsOn, endsOnExclusive, remainingPtSessions, reservedPtSessions, canCancelUnpaid`; quyền hủy được kiểm ở API. Tác vụ thu phí trả thêm `InvoiceSummary`. |
| Ca tập | `ScheduleInterval` gồm `startAt, endAt`. `ClassWrite` thêm `title, type, trainerId, roomId, capacity`. `PtSessionWrite` thêm `trainerId, roomId` và `memberId` khi nhân viên đặt hộ. | `ClassSummary` thêm `id, reservedCount`. `ClassBooking` và `PtSession` thêm `id, memberId, status`. |
| Check-in | `CheckinRequest` gồm `credential, method`. Request mang header `Idempotency-Key`. | `CheckinSummary` gồm `id, memberId, membershipId, checkedInAt, method`. QR trả `qrPayload, expiresAt` khi cấp. |
| Kho và bán lẻ | `InventoryMovementWrite` gồm `productId, type, quantity, reason`, nhập hàng thêm `lotCode, supplierId, expiresOn, unitCostVnd`. `PosOrderWrite` gồm `memberId, items[{productId, quantity}]`. | `ProductSummary` chứa giá, tồn hiện tại và hạn gần nhất. `PosOrderSummary` chứa dòng hàng và giá snapshot, tổng tiền, trạng thái, hóa đơn. |
| Thực đơn và đơn món | `FoodItemWrite` gồm `code, name, description, imageUrl, categoryIds, priceVnd, calories, proteinG, carbohydrateG, fatG, tracksStock, isAvailable`. `FoodOrderWrite` gồm `pickupAt, items[{foodItemId, quantity}]`, thêm `memberId` khi tạo hộ. | `FoodOrderSummary` trả trạng thái, giờ nhận, snapshot giá, tổng VND và tổng calories/protein/carbohydrate/fat. |
| Tài chính | `PaymentWrite` gồm `amountVnd, method, reference`; header `Idempotency-Key`. | `InvoiceSummary` gồm `id, code, type, sourceId, memberId, totalVnd, paidVnd, balanceVnd, status, issuedAt`. `PaymentResult` gồm `id, invoiceId, amountVnd, method, status, confirmedAt, invoiceStatus, balanceVnd`. |
| Thiết bị | `EquipmentWrite` gồm `code, name, type, purchasedOn, costVnd, status, nextMaintenanceOn, roomId`. `MaintenanceWrite` gồm `scheduledAt, description, estimatedCostVnd`. | `EquipmentSummary` và `MaintenanceRecord` trả ID, trạng thái và các trường hiện tại. Hoàn thành bảo trì trả ngày kết thúc, chi phí thực tế và lịch tiếp theo. |
| Thông báo | `NotificationUpdate` gồm `isRead`. | `NotificationSummary` gồm `id, type, title, message, relatedResource, createdAt, readAt`. |

API ghi quyền riêng cho từng thao tác, enum, bộ lọc và các endpoint chuyển trạng thái. Nhân sự cấp quyền tác vụ bằng `StaffTaskGrantsWrite` gồm `grants: string[]`; response trả `userId, grants`. Cấu hình quyền, reset mật khẩu và các DTO nghiệp vụ được triển khai theo phân kỳ trong [TASKS.md](../TASKS.md).

## Kho, vận hành và báo cáo

| Kiểu | Trường trọng yếu |
|---|---|
| `Product` | `id,code,name,categoryId,categoryName,supplierId,supplierName,costVnd,priceVnd,stockQuantity,nearestExpiryOn,lowStockThreshold,isActive,lowStock`. |
| `PosOrder` | `id,orderNo,memberId,memberName,status,createdAt,totalVnd,items,invoice`. Dòng hàng lưu đơn giá và số lượng lúc đặt. |
| `FoodItem` | `id,code,name,description,imageUrl,categoryIds,priceVnd,calories,proteinG,carbohydrateG,fatG,tracksStock,isAvailable,stockQuantity`. |
| `FoodOrder` | `id,code,memberId,memberName,pickupAt,status,statusChangedAt,createdAt,totalVnd,totalCalories,totalProteinG,totalCarbohydrateG,totalFatG,items,invoice`. |
| `RevenueReport` | `from,to,groupBy,totalVnd,breakdown,rows`. Mỗi dòng có `period,totalVnd,membershipVnd,ptVnd,retailVnd,foodVnd`. |
| `MemberReport` | `rows[{period,newMembers}],renewedCount,eligibleCount,renewalRate,activeMembers,expiredMembers`. |
| `TopItem` | `id,name,quantity,totalVnd`. |
| `TrainerCompensation` | `trainerId,trainerName,completedSessions,completedClasses,baseSalaryVnd,commissionVnd,totalVnd`. |
| `Equipment` | `id,code,name,type,purchasedOn,costVnd,status,nextMaintenanceOn,roomId,roomName,maintenanceDue`. |
| `MaintenanceWork` | `id,equipmentId,type,status,scheduledAt,finishedAt,estimatedCostVnd,actualCostVnd,description,result,nextMaintenanceOn`. |

## Tổng quan hội viên

| Kiểu | Trường |
|---|---|
| `MemberDashboard` | `memberId,memberCode,fullName,memberships,upcomingBookings,recentFoodOrder,lastCheckinAt,checkinsThisMonth,unreadNotifications,outstandingVnd`. |
| Phần tử `memberships` | `id,planName,status,startsOn,endsOnExclusive,remainingPtSessions,reservedPtSessions`. |
| Phần tử `upcomingBookings` | `id,classId,kind,title,trainerName,roomName,startAt`. `classId` là `null` cho lịch PT. |
| `recentFoodOrder` | `id,code,status,pickupAt` hoặc `null`. `lastCheckinAt` là `null` nếu chưa check-in. |

Ngày và tháng nghiệp vụ tính theo múi giờ `Asia/Ho_Chi_Minh`. `outstandingVnd` là tổng số dư các hóa đơn chưa tất toán của hội viên.
