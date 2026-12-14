# Hợp đồng REST API FITZONE

Hợp đồng Spring Boot và React. Xem [quy ước DTO và phạm vi đã triển khai](docs/DTO.md). Tất cả đường dẫn trong tài liệu có tiền tố `/api/v1`. Tên trường JSON dùng camelCase. Mã lỗi và enum dùng UPPER_SNAKE_CASE. Phần ví dụ và hướng dẫn tích hợp nằm trong [tài liệu API](docs/API_DOCUMENTATION.md).

## Quy ước

| Chủ đề | Quy ước |
|---|---|
| Xác thực | `Authorization: Bearer <accessToken>`. Mặc định API yêu cầu xác thực. |
| Kết quả | `{"data":{…}}` hoặc `{"data":[…],"pagination":{…}}` |
| Lỗi | `{"error":{"code":"…","message":"…","fields":{},"requestId":"…"}}`. `fields` ánh xạ tên trường sang mảng thông báo. |
| HTTP | 200 truy vấn, cập nhật hoặc xác nhận thanh toán. 201 khi tạo tài nguyên. 202 khi nhận yêu cầu đặt lại mật khẩu. 204 khi xóa hoặc đăng xuất thành công. |
| HTTP lỗi | 400 sai kiểu hoặc cú pháp, 401 phiên hết hạn hoặc thông tin đăng nhập sai, 403 thiếu quyền chức năng, 404 tài nguyên thiếu hoặc ngoài phạm vi sở hữu, 409 xung đột nghiệp vụ, 422 dữ liệu vi phạm validation, 500 lỗi hệ thống. |
| Danh sách | `page` bắt đầu từ 1, `pageSize` mặc định 20 và tối đa 100. `sortBy` theo danh sách trường từng tài nguyên, `sortOrder=asc\|desc`, có ID để ổn định thứ tự. `pagination` gồm `page,pageSize,totalItems,totalPages`. |
| Thời gian | Instant ISO 8601 UTC, ví dụ `2026-12-12T03:00:00Z`. Ngày nghiệp vụ `YYYY-MM-DD`, tính theo `Asia/Ho_Chi_Minh`. Khoảng lịch theo `[startAt,endAt)`. Bộ lọc báo cáo `from,to` bao gồm cả hai ngày. |
| Số | ID dạng chuỗi chữ số để truyền khóa BIGINT. Tiền VND dạng chuỗi số nguyên không dấu phân cách, ví dụ `"85000"`. Số lượng nguyên, macro dinh dưỡng dùng số thập phân. |
| Validation | Bean Validation kiểm tra payload. Service xác nhận quyền trên đối tượng, quy tắc trạng thái, số tiền và quyền sử dụng. Giá, tổng tiền, người xác nhận và thống kê được tính ở server. |
| Cập nhật | `PATCH` nhận trường được phép sửa. Bỏ trường để giữ nguyên. Dùng `null` để xóa giá trị chỉ với trường cho phép rỗng. Trạng thái nghiệp vụ đổi qua endpoint chuyên dụng. |
| Tệp | Báo cáo Excel dùng XLSX và kiểu ô tường minh cho chuỗi, ngày, tiền. API trả `application/vnd.openxmlformats-officedocument.spreadsheetml.sheet` cùng `Content-Disposition`. |

Mã lỗi ban đầu gồm `VALIDATION_ERROR`, `INVALID_CREDENTIALS`, `FORBIDDEN`, `NOT_FOUND`, `DUPLICATE_RESOURCE`, `DEPENDENT_RECORDS`, `ILLEGAL_TRANSITION`, `INSUFFICIENT_STOCK`, `SLOT_CONFLICT`, `CAPACITY_EXCEEDED`, `ENTITLEMENT_REQUIRED`, `IDEMPOTENCY_CONFLICT` và `INTERNAL_ERROR`. Mã được bổ sung theo API từng module. Response lỗi đặt lịch hoặc check-in chỉ mô tả dữ liệu người gọi được phép thấy.

## Kiểm tra sẵn sàng

`GET /api/v1/health` công khai trả HTTP 200 với `{"data":{"status":"UP"}}` khi kết nối MySQL xác thực được. Nếu mất kết nối sau khi khởi động, trả HTTP 503 với `SERVICE_UNAVAILABLE` theo cấu trúc lỗi chung.

## Quyền truy cập

`A` ADMIN, `M` MANAGER, `S` STAFF, `T` TRAINER, `H` MEMBER. `A/M/S` là tác vụ nội bộ tương ứng các quyền phía dưới. `T (phụ trách)` giới hạn theo trainer liên kết với tài khoản và hội viên/lịch được phân công. `H (của mình)` lấy ID hội viên từ principal hoặc kiểm tra sở hữu bằng truy vấn.

| Nghiệp vụ | Quyền |
|---|---|
| Danh mục gói, lớp, PT và thực đơn đang mở | A, M, S, T, H theo loại dữ liệu công khai trong hệ thống |
| Hội viên, gói đăng ký, thao tác tiếp nhận | A, M, S. H cập nhật hồ sơ và xem lịch sử của mình. T xem dữ liệu tối thiểu phục vụ ca phân công. |
| Chỉ số InBody và hồ sơ sức khỏe | A và M theo nghiệp vụ. S cần `HEALTH_RECORDS_WRITE` để nhập và xem trường phục vụ lần tiếp nhận. T được phân công chỉ xem trường liên quan đến buổi tập. H xem hồ sơ của mình. |
| Nhân viên, vai trò và cấu hình | A toàn quyền. M quản lý S và T, không đổi vai trò đặc quyền hoặc quản lý tài khoản A/M. |
| Lịch PT, lớp, phòng tập và điểm danh | A, M quản lý. S hỗ trợ đăng ký, hủy và điểm danh. T sửa lịch làm việc của mình và điểm danh ca được giao. H đăng ký/hủy lịch của mình. |
| Check-in | A, M và S được cấp `CHECKIN_WRITE` gửi lượt và xem lịch sử quầy. H xem mã QR và lịch sử của mình. |
| Danh mục hàng, nguồn cung, điều chỉnh tồn, thực đơn | A, M sửa danh mục. S cần `INVENTORY_WRITE` để nhập/xuất. H xem thực đơn đã công bố. |
| POS, đơn đồ ăn và thu tiền | A, M. S cần `POS_WRITE`, `FOOD_ORDERS_MANAGE` hoặc `PAYMENTS_CONFIRM` theo tác vụ. H tạo và xem đơn đồ ăn của mình, xem trạng thái hóa đơn của mình. |
| Báo cáo, doanh thu và lương PT | A, M. S cần `PAYMENTS_CONFIRM` để xem hóa đơn tại quầy. T xem lịch làm việc của mình. |
| Thiết bị và bảo trì | A, M quản lý. S ghi nhận hỏng và xem tình trạng thiết bị. |
| Thông báo | Tài khoản chỉ xem và đánh dấu đọc thông báo được gửi đến chính mình. |

STAFF có quyền CRM cơ bản từ vai trò. Các quyền tác vụ tùy chọn chỉ áp dụng cho tài khoản có vai trò STAFF đang hoạt động. ADMIN cấp hoặc thu hồi qua endpoint riêng. Quyền được tính ở backend và phiên bị thu hồi khi thay đổi.

Backend kiểm tra quyền ở cấp method và kiểm tra sở hữu ở service. Với thay đổi quyền hoặc vô hiệu hóa, thu hồi phiên tương ứng. Audit log ghi actor, đối tượng, thời điểm, hành động và kết quả. Loại bỏ mật khẩu, reset token và dữ liệu sức khỏe khỏi audit payload. Dữ liệu sức khỏe nhạy cảm được mã hóa tại tầng lưu trữ; DTO hồ sơ trả trường theo quyền và loại phân công.

## Xác thực và quản lý tài khoản

| Method và đường dẫn | Quyền | Đầu vào và kết quả |
|---|---|---|
| POST `/auth/register` | Công khai | `fullName,email,phone,password` → `UserSummary`. Tạo user và member trong một transaction, role MEMBER do server đặt. |
| POST `/auth/login` | Công khai | `email,password` → `accessToken,expiresAt,user`. |
| POST `/auth/logout` | Tài khoản | Thu hồi phiên theo JWT hiện tại → 204. |
| GET `/auth/me` | Tài khoản | `UserSummary` gồm `id,email,fullName,roles,memberId,trainerId` và quyền chức năng dùng cho điều hướng. |
| POST `/auth/password-changes` | Tài khoản | `currentPassword,newPassword` → 204, thu hồi phiên sau khi cập nhật. |
| POST `/auth/password-reset-requests` | Công khai | `email` → 202, thông báo giống nhau với mọi địa chỉ. |
| GET `/password-reset-requests` | A, M giới hạn H/S/T | Danh sách yêu cầu còn hiệu lực, có audit khi truy cập. |
| POST `/password-reset-requests/{id}/grants` | A, M giới hạn H/S/T | Sau khi xác minh danh tính tại quầy, cấp `resetToken,expiresAt` một lần cho nhân sự thực hiện quy trình. |
| POST `/auth/password-resets` | Công khai | `resetToken,newPassword` → 204. Token ngắn hạn, dùng một lần, lưu hash. |
| GET/POST `/users` | A, M giới hạn | Tìm kiếm theo `q,role,isActive,page,pageSize`. Tạo tài khoản bằng `fullName,email,roles,password`. M quản lý các tài khoản chỉ có vai trò S/T. |
| GET/PATCH `/users/{id}` | A, M giới hạn | Chi tiết và cập nhật `fullName,isActive,roles` theo quyền. |
| GET/POST `/employees` và GET/PATCH/DELETE `/employees/{id}` | A, M giới hạn S/T | Lọc `q,status,role,page,pageSize`. Tạo bằng `userId,code,phone,jobTitle,hiredOn,status`; cập nhật giữ nguyên `userId`. Trả `EmployeeSummary` gồm trạng thái hồ sơ và `accountActive`. DELETE lưu trữ hồ sơ. Trạng thái đăng nhập được cập nhật tại `/users/{id}`. |
| PUT `/users/{id}/staff-task-grants` | A | Thay danh sách cấp quyền tùy chọn hiện có với `grants: ["CHECKIN_WRITE", "PAYMENTS_CONFIRM"]`. Chỉ nhận tài khoản STAFF, từ chối mã ngoài danh mục và tài khoản đã vô hiệu. Mảng rỗng thu hồi toàn bộ. Trả `userId,grants`, ghi audit và thu hồi phiên đã cấp. |
| GET `/users/{id}/staff-task-grants` | A, M quản lý S | Trả `userId,grants`. |
| GET/PATCH `/settings/club` | A cho ghi, A/M/S/T/H cho đọc trường công khai | `name,timezone,openingHours,expiryReminderDays`. Ràng buộc timezone của bản triển khai là `Asia/Ho_Chi_Minh`. |
| POST `/members/{id}/account-link-codes` | A, M, S | Sau khi xác minh danh tính tại quầy, cấp `code,expiresAt` cho hồ sơ đang hoạt động có email và chưa liên kết tài khoản. Mã có hiệu lực 10 phút, cấp lại vô hiệu mã cũ. |
| POST `/auth/member-links` | H | Body `code`. Yêu cầu tài khoản cùng email và hồ sơ hiện tại chưa phát sinh nghiệp vụ. Liên kết hồ sơ đã xác minh, lưu trữ hồ sơ rỗng, thu hồi phiên và trả 204. |

Mật khẩu băm BCrypt. JWT ngắn hạn có session ID được đối chiếu với phiên thu hồi được trong MySQL. Throttling cho đăng nhập và đặt lại mật khẩu. Dữ liệu nhạy cảm đi qua body với HTTPS khi triển khai. Bản demo cấp lại mật khẩu tại quầy và thể hiện rõ kênh nội bộ.

## CRM, gói tập và check-in

| Method và đường dẫn | Quyền | Đầu vào và kết quả |
|---|---|---|
| GET/POST `/members` | A, M, S | Lọc `q,status,planId`, sắp xếp `code,fullName,registeredOn,createdAt`. Tạo với `fullName,birthDate,gender,phone,email,address,avatarUrl,notes`. |
| GET/PATCH `/members/{id}` | A, M, S, H bản thân | `MemberSummary` thêm `id,code,registeredOn,status`. Với H, PATCH chỉ cho phép `fullName,birthDate,gender,phone,address,avatarUrl`. |
| DELETE `/members/{id}` | A, M | Lưu trữ hồ sơ đã phát sinh nghiệp vụ và giữ quyền truy xuất lịch sử. |
| GET `/members/{id}/health-records` | A, M, H bản thân, S có `HEALTH_RECORDS_WRITE`, T phụ trách được xem trường được cấp | `HealthRecord` gồm `measuredAt,heightCm,weightKg,bodyFatPercent,muscleMassKg,healthNotes,healthStatus`. Với T, loại `healthNotes,healthStatus`. |
| POST `/members/{id}/health-records` | A, M, S có `HEALTH_RECORDS_WRITE` | Tạo lần đo hoặc ghi nhận tình trạng sức khỏe qua các trường của `HealthRecord`. |
| GET `/members/{id}/memberships` | A, M, S, H bản thân, T phụ trách với trường hạn chế | Danh sách gói đăng ký và quyền còn sử dụng. Hóa đơn đính kèm chỉ hiển thị cho người có quyền tài chính hoặc chính chủ. |
| GET `/members/{id}/payments` | A, M, S có `PAYMENTS_CONFIRM`, H bản thân | Lịch sử đã thu tiền. |
| GET `/members/{id}/checkins` | A, M, S có `CHECKIN_WRITE`, H bản thân | Lịch sử lượt vào cửa hợp lệ. |
| GET `/members/{id}/bookings` | A, M, S, T phụ trách, H bản thân | Lịch sử lớp và PT phục vụ tab lịch tập. |
| GET `/members/{id}/food-orders` | A, M, S có `FOOD_ORDERS_MANAGE`, H bản thân | Lịch sử đơn đồ ăn. |
| GET/POST `/membership-plans` | Quyền đọc danh mục, A/M tạo | `code,name,description,serviceCodes,durationValue,durationUnit,ptSessions,priceVnd,accessWindows,isActive` → `MembershipPlan`. |
| GET/PATCH/DELETE `/membership-plans/{id}` | Quyền đọc danh mục, A/M sửa và xóa | Xóa gói chưa có đăng ký liên quan. Giá và điều kiện khi mua được lưu theo giao dịch. |
| POST `/members/{id}/memberships` | A, M, S, H bản thân | `planId,requestedStartOn` → `Membership` và `InvoiceSummary` trong một transaction. |
| GET `/member-memberships/{id}` và `/member-memberships/{id}/transactions` | A, M, S, H bản thân | Chi tiết và lịch sử sự kiện. |
| POST `/member-memberships/{id}/renewals` | A, M, S, H bản thân | `planId` → giao dịch gia hạn và hóa đơn. Ngày bắt đầu theo ngày kết thúc gói cũ hoặc ngày tất toán nếu gói đã hết hạn. |
| POST `/member-memberships/{id}/upgrades` | A, M, S | `targetPlanId` → gói mới chờ và hóa đơn. Giá gói đích áp dụng tại thời điểm đặt. Gói cũ chuyển hiệu lực khi giao dịch tất toán. |
| GET `/member-memberships/{id}/freezes` | A, M, S, H bản thân | Danh sách kỳ bảo lưu gồm ID và ngày tiếp tục. |
| POST `/member-memberships/{id}/freezes` | A, M, S | `startOn,endOnExclusive,reason` → thời gian bảo lưu. Ngày hết hạn dịch theo số ngày bảo lưu. |
| POST `/member-memberships/{id}/freezes/{freezeId}/resumptions` | A, M, S | `resumedOn,reason` → kết thúc bảo lưu sớm và tính lại ngày hết hạn theo số ngày thực tế. |
| POST `/member-memberships/{id}/cancellations` | A, M, S | `reason` → hủy đăng ký chờ khi chưa thu tiền, ghi sự kiện và chuyển hóa đơn sang `VOID`. |
| POST `/member-memberships/{id}/transfers` | A, M, S | `targetMemberId,reason` → chuyển phần quyền còn lại, lưu lịch sử chủ cũ và chủ mới. |
| POST `/checkins` | A, M, S có `CHECKIN_WRITE` | `credential,method` với `MEMBER_CODE` hoặc `DEMO_QR`, header `Idempotency-Key` UUID → tạo lượt thành công và snapshot tối thiểu. |
| GET `/checkins` | A, M, S có `CHECKIN_WRITE` | Lịch sử với `memberId,from,to`. |
| POST `/members/{id}/checkin-credentials` | H bản thân | `qrPayload,expiresAt`. Mã mô phỏng ngắn hạn được tiêu thụ một lần khi check-in hợp lệ tại quầy. Backend chỉ lưu hash. Lưu lượt và tiêu thụ mã đồng thời. Với lần gửi lại đúng actor, khóa và nội dung, trả kết quả đã ghi. |

`Membership` gồm `id,memberId,planId,status,startsOn,endsOnExclusive,remainingPtSessions,reservedPtSessions,canCancelUnpaid`. `canCancelUnpaid` báo hóa đơn chờ chưa thu tiền. API hủy vẫn yêu cầu vai trò vận hành. Gói mới có `PENDING_PAYMENT` đến khi tất toán. Gói được cấp quyền khi đang hiệu lực và nằm trong khung giờ, với `serviceCodes` gồm `GYM,PT,YOGA,GROUP_GYM,ZUMBA,BOXING`. Trạng thái gồm `PENDING_PAYMENT,ACTIVE,FROZEN,EXPIRED,CLOSED,CANCELLED` theo kỳ hạn và hiệu lực thực tế. `durationUnit` nhận `DAY` hoặc `MONTH`. Kỳ tháng cộng theo lịch. `accessWindows` gồm `weekday,opensAt,closesAt`; cùng kiểu với `openingHours`. `weekday` là thứ ISO 1–7, giờ `HH:mm` địa phương và `24:00` hợp lệ ở cuối đoạn. Chia đoạn qua nửa đêm thành hai đoạn. Thiếu cửa sổ giờ CLB là ngày đóng cửa; gói không khai báo cửa sổ riêng dùng giờ CLB. Bảo lưu hoặc chuyển nhượng kiểm tra lịch tương lai và từ chối xung đột kèm lý do. Bảo lưu không kéo dài gói vào kỳ cùng loại đã đăng ký tiếp theo. Đăng ký hoặc gia hạn thu đủ muộn giữ nguyên thời lượng, bắt đầu ở kỳ khả dụng đầu tiên nếu gói cùng loại đã phủ một phần thời gian. Check-in bị từ chối trả 409 cùng mã `MEMBER_INACTIVE`, `MEMBERSHIP_EXPIRED`, `MEMBERSHIP_FROZEN`, `OUTSIDE_ACCESS_WINDOW` hoặc `ENTITLEMENT_REQUIRED`. Chỉ check-in hợp lệ được thêm vào lịch sử truy cập thành công.

## PT, lịch và lớp tập

| Method và đường dẫn | Quyền | Đầu vào và kết quả |
|---|---|---|
| GET/POST `/trainers` | Đọc danh mục, A/M tạo | `code,fullName,phone,email,specialties,yearsExperience,salaryVnd,commissionRate,isActive,userId`. Trường nhân sự và lương giới hạn A/M. |
| GET/PATCH/DELETE `/trainers/{id}` | Quyền đọc danh mục, A/M cập nhật | Xóa bằng ngừng hoạt động khi đã có lịch sử. |
| GET/POST `/trainers/{id}/assignments` và PATCH `/trainers/{id}/assignments/{assignmentId}` | A, M quản lý, T chính mình cho đọc | `memberId,startsOn,endsOn` → phân công hội viên theo kỳ. |
| GET/POST `/trainers/{id}/work-schedules` | A, M, T chính mình | `startAt,endAt` → ca làm việc. |
| PATCH/DELETE `/trainers/{id}/work-schedules/{scheduleId}` | A, M, T chính mình | Từ chối nếu ca mới làm mất thời gian đã đặt. |
| GET `/trainers/{id}/availability` | A, M, S, T, H | `from,to` là instant. `durationMinutes` là độ dài tối thiểu của khoảng trống. Kết quả là các khoảng PT rảnh trong giờ mở cửa CLB. Khi đặt, client gửi thời điểm bắt đầu và kết thúc của buổi, server kiểm tra lại quyền gói và khả năng đặt. |
| GET/POST `/rooms` và GET/PATCH/DELETE `/rooms/{id}` | Đọc danh mục, A/M ghi | `code,name,capacity,isActive` → `Room`. |
| GET/POST `/classes` và GET/PATCH/DELETE `/classes/{id}` | Đọc danh mục, A/M ghi | `title,type,trainerId,roomId,startAt,endAt,capacity` → `ClassSummary` gồm số chỗ đã giữ. Lọc `type,trainerId,roomId,from,to`. |
| GET/POST `/classes/{id}/bookings` | A, M, S, T phụ trách cho đọc, H cho tạo đặt của mình | Staff gửi `memberId`. Hội viên được xác định từ token. |
| POST `/class-bookings/{id}/cancellations` | A, M, S, H bản thân | `reason` → booking `CANCELLED`, nhả chỗ trong cùng giao dịch. |
| POST `/class-bookings/{id}/attendance` | A, M, S, T phụ trách | `status` là `ATTENDED` hoặc `NO_SHOW`. |
| GET/POST `/pt-sessions` | A, M, S, T phụ trách cho đọc, H bản thân | `trainerId,roomId,startAt,endAt`; người vận hành gửi thêm `memberId`. |
| POST `/pt-sessions/{id}/cancellations` | A, M, S, T phụ trách, H bản thân | `reason` → `CANCELLED`, trả suất giữ. |
| POST `/pt-sessions/{id}/attendance` | A, M, S, T phụ trách | `status` là `COMPLETED` hoặc `NO_SHOW`. Hoàn thành chỉ trừ đúng một buổi. |

`ClassBooking` và `PtSession` trả về `id,memberId,trainerId,startAt,endAt,status` và `classId` hoặc `roomId,membershipId`. Class type ban đầu `YOGA,GROUP_GYM,ZUMBA,BOXING`. Kiểm tra lịch trên cả hai loại đặt chỗ đối với hội viên, PT và phòng. Lịch phải nằm trong ca làm việc của PT. Lịch nhóm phải còn chỗ và hội viên phải có quyền cho toàn khoảng học. Transaction khóa các tài nguyên liên quan trước khi đọc lại điều kiện. Hội viên hủy trước giờ bắt đầu. Nhân sự ghi nhận kết quả sau giờ bắt đầu. Tạo hoặc hoàn thành lặp lại không tăng số chỗ hoặc trừ lại số buổi.

## Kho, POS và thực đơn

| Method và đường dẫn | Quyền | Đầu vào và kết quả |
|---|---|---|
| GET/POST `/categories`, `/suppliers` và GET/PATCH/DELETE `/{resource}/{id}` | A, M, S xem, A/M ghi | Danh mục `code,name,isActive`. Nhà cung cấp `code,name,phone,email,address,isActive`. |
| GET/POST `/products` và GET/PATCH/DELETE `/products/{id}` | A, M, S xem, A/M ghi | `code,name,categoryId,supplierId,costVnd,priceVnd,lowStockThreshold,isActive`. `stockQuantity` và `nearestExpiryOn` chỉ đọc và được tổng hợp từ lô. Lọc `q,categoryId,lowStock,isActive`. |
| GET/POST `/inventory-transactions` | A, M, S có `INVENTORY_WRITE` | `productId,type,quantity,reason`. `RECEIPT` thêm `lotCode,supplierId,expiresOn,unitCostVnd`. `ISSUE` chọn lô gần hết hạn trước, POS dùng tồn khả dụng chưa hết hạn theo cùng thứ tự. Lọc `productId,lotId,type,from,to`. Chuyển động `SALE` từ POS sinh ở server và chỉ đọc. |
| GET/POST `/pos-orders` | A, M, S có `POS_WRITE` | `memberId` tùy chọn và `items[{productId,quantity}]` → đơn chờ và hóa đơn với giá chụp theo thời điểm đặt. |
| GET `/pos-orders`, `/pos-orders/{id}`, POST `/pos-orders/{id}/cancellations` | A, M, S có `POS_WRITE` | Xem đơn, hủy trước khi nhận tiền với `reason`. Trạng thái POS `PENDING` chuyển `COMPLETED` khi tất toán hoặc `CANCELLED` khi hủy đơn chờ. |
| GET/POST `/food-categories` và GET/PATCH/DELETE `/food-categories/{id}` | Đọc danh mục, A/M ghi | `code,name,isActive`. |
| GET/POST `/food-items` và GET/PATCH/DELETE `/food-items/{id}` | Đọc danh mục, A/M ghi | `code,name,description,imageUrl,categoryIds,priceVnd,calories,proteinG,carbohydrateG,fatG,tracksStock,isAvailable`. Lọc `q,categoryId,minCalories,maxCalories,available`. Trường `stockQuantity` chỉ đọc. |
| GET/POST `/food-inventory-transactions` | A, M, S có `INVENTORY_WRITE` | `foodItemId,type,quantity,reason` với `RECEIPT` hoặc `ISSUE` khi món theo dõi tồn. `SALE` sinh ở server và chỉ đọc. |
| GET/POST `/food-orders` | A, M, S có `FOOD_ORDERS_MANAGE`, H bản thân | `pickupAt,items[{foodItemId,quantity}]`, A/M/S gửi thêm `memberId`. Trả đơn `PENDING` và hóa đơn. Lọc `status,memberId,from,to`. |
| GET `/food-orders/{id}` | A, M, S có `FOOD_ORDERS_MANAGE`, H bản thân | `FoodOrderSummary` kèm item, đơn giá và nội dung dinh dưỡng chụp lại. |
| POST `/food-orders/{id}/status-transitions` | A, M, S có `FOOD_ORDERS_MANAGE` | `toStatus,reason` theo đồ thị trạng thái. |
| POST `/food-orders/{id}/cancellations` | A, M, S có `FOOD_ORDERS_MANAGE`, H bản thân | `reason`. Chỉ đơn chưa nhận thanh toán được hủy trong luồng demo. |

Giỏ hàng trên UI giữ ID và số lượng trong bộ nhớ. Hiển thị dinh dưỡng tham khảo theo dữ liệu thực đơn. Khi đặt, backend đọc lại danh mục, kiểm tra tồn và tính giá cùng snapshot dinh dưỡng. Tổng đơn trong response gồm `totalVnd,totalCalories,totalProteinG,totalCarbohydrateG,totalFatG`. Thời gian lấy phải trong giờ vận hành và ở tương lai. POS và đồ ăn kiểm tra tồn lần cuối khi thu tiền. Đơn đồ ăn chuyển `PENDING → CONFIRMED` khi đã thanh toán đủ, sau đó thao tác tại quầy theo `PREPARING → READY → COMPLETED`. Đơn chưa nhận tiền có thể chuyển `CANCELLED`. Món đã có giao dịch dùng ẩn hoặc ngừng bán để giữ lịch sử. Chỉ số dinh dưỡng là dữ liệu tham khảo.

## Tài chính và báo cáo

| Method và đường dẫn | Quyền | Đầu vào và kết quả |
|---|---|---|
| GET `/invoices` và `/invoices/{id}` | A, M, S có `PAYMENTS_CONFIRM`, H bản thân | Lọc `type,status,memberId,from,to`. `InvoiceSummary` gồm `id,code,type,sourceId,memberId,totalVnd,paidVnd,balanceVnd,status,issuedAt`. |
| POST `/invoices/{id}/payments` | A, M, S có `PAYMENTS_CONFIRM` | Header `Idempotency-Key`, body `amountVnd,method,reference` → `PaymentResult`. |
| GET `/payments` và `/payments/{id}` | A, M, S có `PAYMENTS_CONFIRM`, H bản thân | Lọc `method,type,memberId,from,to`. |
| GET `/debts` và `/debts/{id}` | A, M, S có `PAYMENTS_CONFIRM`, H bản thân | Lọc `status,memberId`. `DebtSummary` gồm `invoiceId,memberId,balanceVnd,status,dueOn`. |
| GET `/dashboard` | A, M, S với số liệu vận hành theo quyền | `from,to` lọc phân tích hội viên mới, cơ cấu doanh thu và xếp hạng. Dashboard giữ bộ đếm hiện tại và chuỗi doanh thu 7 ngày/12 tháng ở phạm vi mặc định. |
| GET `/reports/revenue` và `/reports/revenue/export` | A, M | `from,to,groupBy` với `DAY,MONTH,YEAR`; tổng và cơ cấu theo `MEMBERSHIP,PT,RETAIL,FOOD`. Export `format=xlsx`. |
| GET `/reports/members` | A, M | `from,to,groupBy` → nhóm số hội viên mới, tình trạng và tỷ lệ gia hạn. Công bố tử số và mẫu số. |
| GET `/reports/top-items` | A, M | `from,to,type,limit` → số lượng bán đã thanh toán, loại `PRODUCT,FOOD`. |
| GET `/reports/trainer-compensation` | A, M | `from,to,trainerId` → số ca hoàn thành, lương và hoa hồng mô phỏng theo dữ liệu cấu hình, kỳ và kết quả dạy. |
| GET `/dashboard/member` | H có hồ sơ đang hoạt động | Trả `MemberDashboard` cho hội viên gắn với phiên đăng nhập. Gồm gói hiện hành, lịch lớp và PT sắp tới, đơn món gần nhất, lượt check-in, số thông báo chưa đọc và tổng số tiền còn phải trả. [DTO](docs/DTO.md#tổng-quan-hội-viên) |

`PaymentResult` gồm `id,invoiceId,amountVnd,method,status,confirmedAt,invoiceStatus,balanceVnd`. Chấp nhận `CASH,BANK_TRANSFER` do nhân sự xác nhận sau khi nhận tiền. `reference` là mã giao dịch duy nhất, bắt buộc cho chuyển khoản. Gửi lại cùng mã bằng yêu cầu thu khác trả `PAYMENT_REFERENCE_EXISTS`. Thanh toán POS/FOOD và nâng cấp gói toàn phần. Mua mới và gia hạn gói chấp nhận từng phần. Hóa đơn `OPEN → PARTIALLY_PAID → PAID` tùy khoản trả, có `VOID` trong luồng hủy chưa nhận tiền. Tạo hoặc cập nhật công nợ từ số dư còn lại, giữ lịch sử khi trả hết. Với gói/PT, backend khóa hội viên và gói trước hóa đơn. Với POS/đồ ăn, khóa các tài nguyên liên quan theo thứ tự trong [thiết kế database](DATABASE.md#khóa-và-phục-hồi). Ghi thanh toán, công nợ, trạng thái nguồn và thay đổi tồn trong cùng transaction. Gửi lại cùng khóa và cùng payload giữ nguyên ID và nội dung giao dịch. Trạng thái và số dư hóa đơn trong response phản ánh thời điểm truy vấn lại. Cùng khóa khác nội dung nhận 409, và khóa mới sau khi đã tất toán cũng không thể thu quá số dư. Nếu lô hoặc món thiếu khi thu đủ tiền, mọi thay đổi của lượt thu, tồn kho và đơn được hoàn tác. Doanh thu lấy mỗi payment `CONFIRMED` một lần theo `confirmedAt`, gồm cả phần đã trả của hóa đơn gói chưa tất toán.

## Thiết bị, bảo trì và thông báo

| Method và đường dẫn | Quyền | Đầu vào và kết quả |
|---|---|---|
| GET/POST `/equipment` và GET/PATCH/DELETE `/equipment/{id}` | A/M quản lý, S đọc | `code,name,type,purchasedOn,costVnd,status,nextMaintenanceOn,roomId`. Lọc `q,type,status,maintenanceDueBefore`. Lưu trữ thiết bị có lịch sử. |
| POST `/equipment/{id}/fault-reports` | A, M, S | `description,reportedAt` → biên bản hỏng hóc và trạng thái thiết bị. |
| GET/POST `/equipment/{id}/maintenance-records` | A, M, S đọc, A/M ghi | `scheduledAt,description,estimatedCostVnd` → lịch bảo trì. |
| POST `/maintenance-records/{id}/completions` | A, M | `finishedAt,actualCostVnd,result,nextMaintenanceOn` → hoàn thành lịch và cập nhật trạng thái thiết bị trong một giao dịch. |
| GET `/notifications` | Tài khoản | `type,isRead` → `id,type,title,message,relatedResource,createdAt,readAt`. |
| PATCH `/notifications/{id}` | Tài khoản sở hữu | `isRead` → trạng thái đọc. |

Thông báo nội bộ tạo từ sự kiện hoặc tác vụ định kỳ. Dùng khóa chống trùng theo người nhận, loại và sự kiện/ngày kỳ hạn. Nhóm thông báo gồm hết hạn gói, sinh nhật, lịch tập, đơn xác nhận/hoàn thành, bảo trì và tồn thấp.

### Quy ước báo cáo và bảo trì

- Báo cáo dùng ngày Việt Nam. Chuỗi theo ngày, tháng hoặc năm có cột `period` và số tiền VND theo nguồn. Các kỳ chưa thu có giá trị 0. Doanh thu đã thu từng phần của gói vẫn nằm trong ngày thực thu.
- Tỷ lệ gia hạn tính số kỳ gói đã tới ngày kết thúc trong khoảng lọc có kỳ gia hạn kế tiếp đã tất toán, chia cho tổng số kỳ đã tới ngày kết thúc đủ điều kiện. Trả cả tử số, mẫu số và phần trăm.
- Xếp hạng sản phẩm/món chỉ dùng số lượng dòng từ hóa đơn đã thanh toán. Không nhân số lượng lên theo số giao dịch thu. Lương PT mô phỏng phân bổ theo số ngày của biểu lương có hiệu lực. Hoa hồng lấy từ buổi PT đã hoàn thành.
- Thiết bị có lịch sử được chuyển sang `RETIRED` khi xóa. Mỗi thiết bị chỉ có một việc sửa hoặc bảo trì đang mở. Ghi báo hỏng và hẹn lịch cập nhật trạng thái cùng lịch sử. Hoàn thành giữ chi phí thực tế và ngày tiếp theo. Thời điểm hoàn thành phải từ lúc tạo phiếu trở đi. Chỉ phiếu sửa chữa tất toán các sự cố đã được ghi nhận trước khi mở phiếu. Bảo trì định kỳ giữ lại sự cố chưa xử lý.
- Báo cáo Excel dùng XLSX. Khoản thu có hơn 15 chữ số được lưu dưới dạng ô chữ để giữ nguyên giá trị VND.
