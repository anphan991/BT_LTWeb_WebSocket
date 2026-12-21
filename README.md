# WebSocket — Chat Hỗ trợ Khách hàng Trực tuyến (ShopSpringBoot)

Ứng dụng thương mại điện tử **ShopSpringBoot** tích hợp hệ thống **Chat Hỗ trợ Khách hàng Realtime** xây dựng trên **Spring Boot 4.1.1**, **Java 17+**, **Spring Security 7**, **WebSocket (STOMP + SockJS)**, **Thymeleaf Layout Dialect** và **Spring Data JPA (MySQL 8 / H2)**.

## Tính năng & Phân quyền

- **Khách hàng (`USER` & Khách vãng lai)**:
  - Widget chat nổi trên các trang người dùng và cổng chat `/support/chat`.
  - Tạo yêu cầu theo chủ đề, đính kèm sản phẩm, nhận phản hồi tự động của hệ thống khi mở yêu cầu hoặc chào hỏi (`hi`, `hello`, `alo`, `xin chào`...), xem chỉ báo đang nhập và trạng thái CSKH trực tuyến.
  - Trang chi tiết sản phẩm (`/products/{id}`) mở công khai để khách xem link sản phẩm CSKH gửi mà không bị văng ra trang đăng nhập.
- **Nhân viên CSKH (`CSKH`)**:
  - Đăng nhập chuyển thẳng vào Quầy CSKH riêng (`/support/desk` hoặc `/cskh`), tách biệt hoàn toàn khỏi thanh quản trị Admin.
  - Tiếp nhận hội thoại, trả lời realtime, dùng mẫu trả lời nhanh, gửi gợi ý sản phẩm và cập nhật trạng thái (`OPEN`, `IN_PROGRESS`, `RESOLVED`).
- **Quản trị viên (`ADMIN`)**:
  - Toàn quyền quản trị hệ thống (`/dashboard`, người dùng, danh mục) và truy cập `/admin/support` để giám sát hoặc xóa cuộc hội thoại.

## Tài khoản mẫu

Hệ thống tự khởi tạo sẵn khi chạy qua `DataInitializer`:

| Vai trò | Username | Mật khẩu | Trang sau đăng nhập |
| --- | --- | --- | --- |
| `ADMIN` | `admin` | `123456` | `/dashboard` |
| `CSKH` | `support` | `123456` | `/support/desk` |
| `USER` | `user01` | `123456` | `/home` |

## Cài đặt & Chạy ứng dụng

- **Port mặc định**: `8088` (cấu hình trong `src/main/resources/application.properties`).
- **Database MySQL mặc định**: `bt_websocket` (tạo file `src/main/resources/db.properties` từ `src/main/resources/db.properties.example` nếu cần đổi user/password MySQL).

Chạy với MySQL:
```powershell
mvn spring-boot:run
```

Hoặc chạy nhanh với H2 (không cần MySQL):
```powershell
mvn spring-boot:run -Dspring-boot.run.profiles=h2
```

Chạy kiểm thử & đóng gói:
```powershell
mvn clean package
```

## Đường dẫn chính & Mẹo kiểm thử

- Trang chủ / Khách hàng: `http://localhost:8088/` và `http://localhost:8088/support/chat`
- Quầy CSKH (`support`): `http://localhost:8088/support/desk`
- Quản lý CSKH (`admin`): `http://localhost:8088/admin/support`

> **Lưu ý khi test 2 vai trò song song trên cùng máy**: Nên mở **CSKH** ở `http://localhost:8088` và **Khách hàng** ở **cửa sổ ẩn danh** hoặc `http://127.0.0.1:8088` để cookie phiên đăng nhập (`JSESSIONID`) không ghi đè lẫn nhau.
# BT_LTWeb_WebSocket
