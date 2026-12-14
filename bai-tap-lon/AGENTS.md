# Quy tắc làm việc FITZONE GYM & YOGA

- Đọc [PLAN.md](PLAN.md), [TASKS.md](TASKS.md), [ARCHITECTURE.md](ARCHITECTURE.md), [DATABASE.md](DATABASE.md) và [API.md](API.md) trước khi sửa mã.
- Dùng skill tương ứng trong `~/.codex/skills`: frontend-ui-engineering khi làm UI, debugging-and-error-recovery khi chẩn đoán lỗi, code-review-and-quality khi review, code-simplification khi đơn giản hóa và test-driven-development khi kiểm thử. Thông báo skill khi bắt đầu dùng. Lập kế hoạch ngắn trước khi viết mã và nêu kết quả kiểm tra sau khi sửa.
- Tách nghiệp vụ Java khỏi HTTP và giao diện. Thay đổi API hoặc schema phải cập nhật hợp đồng và thông báo cho các phần phụ thuộc trước khi tích hợp.
- Mỗi agent làm đúng nhóm tệp ở [ma trận sở hữu](docs/agents/README.md). Lead điều phối tệp chung và thứ tự migration. Không sửa đè thay đổi, xóa branch, xóa worktree, reset lịch sử, push hay merge vào main khi chưa được phép.
- Dữ liệu nghiệp vụ lấy từ MySQL. Chỉ cấu hình demo mới tạo tài khoản và dữ liệu mẫu. Không ghi thông tin xác thực hay bí mật thật vào Git hoặc log. UI dùng tiếng Việt.
- Ghi bằng chứng chạy thật vào [TEST_REPORT.md](TEST_REPORT.md). Với lỗi thực tế, ghi điều kiện và bước kiểm tra vào [BUGS.md](BUGS.md). Hạng mục chưa chạy giữ trạng thái chưa kiểm thử.
- Bàn giao theo mẫu trong [docs/agents](docs/agents/README.md). Báo cáo bằng tiếng Việt sau từng giai đoạn theo [PLAN.md](PLAN.md).
