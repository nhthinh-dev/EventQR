# Nghiệm thu bảo mật EventQR

Đối chiếu với bảng 8.1 trong `KE_HOACH_BAO_MAT.md`. "Test" là test tự động, chạy lại được bằng `mvn test` (thư mục `backend/`) và `flutter test` (thư mục `event_ticket_app/`). "Chạy thật" là kiểm tra tay ngày 14/12/2026 với MySQL 8.0.46 và máy ảo Android 15.

| # | Cơ chế | Bằng chứng |
|---|---|---|
| 1 | BCrypt cost 12, chính sách mật khẩu | Test `AuthHardeningTest.passwordsUseBcrypt12AndLegacyHashesAreUpgradedOnLogin`, `InputValidationTest.registerRejectsWeakLongPhoneAndFutureDob`. Chạy thật: hash `$2a$10$` của DB cũ thành `$2a$12$` sau khi đăng nhập |
| 2 | JWT: sửa, hết hạn, thu hồi, chống dò mật khẩu | Test `AuthHardeningTest` (9 test), `PasswordRotationSessionTest`, `LockRevocationAtomicityTest` |
| 3 | RBAC | Test `SecurityAcceptanceTest.authorizationMatrix`: 10 endpoint × 5 vai trò (bảng 8.2) |
| 4 | Từ chối mặc định, CORS, 401/403 | Test `SecurityAcceptanceTest.everyApiEndpointRejectsAnonymousExceptLoginAndRegister` (quét mọi endpoint đang có), `EventAccessControlTest.undeclaredEndpointsAreDeniedAndRolesAreEnforced`, `corsAllowsConfiguredOriginsOnly`. Chạy thật: Swagger tắt ở `prod` |
| 5 | Chống IDOR, ảnh check-in riêng tư | Test `EventAccessControlTest` (10 test) |
| 6 | Mã vé 60 bit không trùng | Test `QrTokenServiceTest.ticketCodesAre60BitCrockfordAndUnique` (100.000 mã), ràng buộc `UNIQUE(ticket_code)` |
| 7 | Kiểm tra trạng thái vé tại một chỗ (`TicketGate`) | Test `TicketLifecycleTest`, `FunctionalRegressionTest` |
| 8 | Chống replay bằng QR động | Test `QrTokenServiceTest`. Chạy thật: giải mã QR từ màn hình máy ảo, server chấp nhận; ảnh chụp cũ hơn 3 phút → `QR_EXPIRED`; nhập mã tay → `QR_INVALID` |
| 9 | Chống check-in hai lần | Test `TicketLifecycleTest.concurrentCheckInsAdmitExactlyOnce` (4 request đồng thời, đúng 1 thành công) |
| 10 | Flutter Secure Storage | Test `auth_session_test.dart`. Chạy thật: `shared_prefs` chỉ có dữ liệu mã hóa, đăng xuất hoặc token bị thu hồi thì token bị xóa |
| 11 | Android Keystore, chặn sao lưu | Chạy thật: khóa AES được bọc RSA-OAEP, `bmgr backupnow` trả về `Backup is not allowed` |
| 12 | HTTPS/TLS | Test `SecurityAcceptanceTest.hstsIsSentOnlyOverHttps`, `app_config_test.dart`. Chạy thật: TLS 1.3 (API và MySQL; cấu hình chỉ bật TLS 1.2 và 1.3), cổng 8080 không mở, client không tin CA dev thì không kết nối được; APK release từ chối chứng chỉ dev, và dừng ngay khi mở nếu build thiếu `API_BASE_URL` |
| 13 | Kiểm tra đầu vào, upload | Test `InputValidationTest` |
| 14 | Chống SQL injection | Test `SecurityAcceptanceTest.sqlInjectionInLoginIsJustAWrongCredential`, `sourceHasNoNativeOrJdbcQueries`. Chạy thật: `prod` chạy được với tài khoản DB chỉ có `SELECT, INSERT, UPDATE, DELETE` |
| 15–17 | Log đăng nhập, đặt vé, check-in | Test `AuditLogTest`. Chạy thật: log ghi IP thật của client khi đứng sau reverse proxy |

## Nâng cấp dữ liệu (chạy thật trên MySQL)

- DB tạo từ `schema.sql` của commit đầu tiên, có dữ liệu mẫu, chạy lần lượt `upgrade-legacy-schema.sql` rồi `upgrade-phase2.sql` đến `upgrade-phase5.sql`, mỗi script hai lần: không lỗi, kiểu cột trùng với DB cài mới từ `schema.sql`, backend `prod` (`ddl-auto=validate`) khởi động được.
- `migrate-uploads-phase4.ps1` và `rollback-uploads-phase4.ps1`: chuyển, đảo ngược rồi chuyển lại, URL trong DB và file đều đúng.

## Chưa kiểm tra

- Quét QR bằng camera điện thoại thật, và chụp ảnh check-in từ app.
- Đăng nhập trọn vẹn bằng APK release: cần server có chứng chỉ thật (các luồng trên chạy bằng APK debug).
- iOS và bản Flutter web.
- Reverse proxy với chứng chỉ Let's Encrypt trên domain thật (mới giả lập bằng header `X-Forwarded-*`).
- Quét tự động ở mục 8.4 (OWASP ZAP, dependency-check).
