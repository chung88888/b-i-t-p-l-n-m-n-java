# Cài đặt FITZONE GYM & YOGA

Thực hiện [quy trình cài đặt và chạy](../README.md#chạy-tại-máy-cá-nhân). Các lựa chọn dưới đây dành cho máy macOS Intel được dùng để kiểm thử.

## Công cụ

| Công cụ | Cách chuẩn bị |
|---|---|
| Java 17 | Dùng gói Temurin JDK 17 macOS x64 dạng TAR.GZ trong thư mục có quyền ghi và trỏ `JAVA_HOME` vào `Contents/Home` của JDK giải nén. Có thể dùng JDK 17 đã cài sẵn ở máy khác. [Temurin JDK 17 x64](https://adoptium.net/temurin/releases/?arch=x64&os=mac&package=jdk&version=17) |
| Maven | Ghi phiên bản và checksum của Maven vào Maven Wrapper. Dùng `./mvnw -v` để xác minh wrapper dùng Java 17. [Apache Maven Wrapper](https://maven.apache.org/tools/wrapper/) |
| Node | Chuẩn Node 22 LTS từ 22.12 và lockfile npm. Giai đoạn khởi tạo đã chạy với Node 22.22.0. [Yêu cầu Vite](https://vite.dev/guide/) |
| MySQL | Dùng MySQL Community 8.4 LTS có bản phát hành cho đúng kiến trúc, hoặc máy MySQL 8.4 từ xa có quyền. Máy hiện dùng macOS 15 x86_64. Xác minh có gói native x86_64 cho phiên bản vá chọn trước khi tải, vì trang tải 8.4 mới nhất lúc kiểm kê chỉ liệt kê gói ARM cho macOS. [MySQL 8.4](https://dev.mysql.com/downloads/mysql/8.4.html), [trang phiên bản có x86_64 lúc kiểm kê](https://dev.mysql.com/downloads/mysql/?version=8.4.11) |

Lần kiểm thử dùng JDK 17.0.21.1, Maven 3.9.11, Node 22.22.0 và MySQL 8.4.11 trong thư mục tạm. Các phiên tải, cài đặt và chạy thử chỉ dùng tài nguyên dự án. Xem [báo cáo kiểm thử](../TEST_REPORT.md) cho bằng chứng từng lệnh.
