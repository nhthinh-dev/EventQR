# Kế hoạch hoàn thiện bảo mật EventQR (≈60% → 100%)

> Tài liệu hướng dẫn từng bước để tích hợp đầy đủ 7 nhóm cơ chế bảo mật đã đề ra, **giữ nguyên các chức năng hiện có** (đăng ký, đăng nhập, đặt/hủy vé, QR, quét check-in kèm ảnh, quản trị).
> Mỗi Phase là một commit độc lập, làm xong Phase nào chạy **Checklist hồi quy** của Phase đó rồi mới sang Phase tiếp.

---

## Mục lục

- [0. Nguyên tắc không phá vỡ](#0-nguyên-tắc-không-phá-vỡ)
- [Lộ trình tổng quan](#lộ-trình-tổng-quan)
- [Checklist hồi quy (chạy sau mỗi Phase)](#checklist-hồi-quy-chạy-sau-mỗi-phase)
- [Phase 0 – Chuẩn bị, dọn repo, tách secret](#phase-0--chuẩn-bị-dọn-repo-tách-secret)
- [Phase 1 – Xử lý lỗi & kiểm tra dữ liệu đầu vào](#phase-1--xử-lý-lỗi--kiểm-tra-dữ-liệu-đầu-vào)
- [Phase 2 – Ghi log truy vết (Audit log)](#phase-2--ghi-log-truy-vết-audit-log)
- [Phase 3 – BCrypt + JWT + chống brute-force](#phase-3--bcrypt--jwt--chống-brute-force)
- [Phase 4 – RBAC, Spring Security, chống IDOR](#phase-4--rbac-spring-security-chống-idor)
- [Phase 5 – QR duy nhất, trạng thái vé, chống Replay & Double check-in](#phase-5--qr-duy-nhất-trạng-thái-vé-chống-replay--double-check-in)
- [Phase 6 – Flutter Secure Storage & Android Keystore](#phase-6--flutter-secure-storage--android-keystore)
- [Phase 7 – HTTPS/TLS toàn tuyến](#phase-7--httpstls-toàn-tuyến)
- [Phase 8 – Kiểm thử bảo mật & nghiệm thu 100%](#phase-8--kiểm-thử-bảo-mật--nghiệm-thu-100)
- [Phụ lục A – Cấu hình mới](#phụ-lục-a--cấu-hình-mới)
- [Phụ lục B – Script migration dữ liệu](#phụ-lục-b--script-migration-dữ-liệu)

---

## 0. Nguyên tắc không phá vỡ

1. **Không đổi URL, HTTP method, tên field** của request/response đang được Flutter dùng. Chỉ được **thêm** field mới (Flutter bỏ qua field lạ).
2. **Giữ nguyên định dạng lỗi** `{success, errorCode, message, timestamp}` và giữ nguyên `errorCode` của các tình huống cũ. Tình huống mới thì dùng `errorCode` mới.
3. **Backend làm trước, Flutter làm sau** trong cùng Phase. Backend mới phải chạy được với app Flutter cũ (ví dụ: QR tĩnh cũ vẫn check-in được qua đường “nhập tay”). **Hai ngoại lệ có ghi rõ thứ tự:** ảnh check-in riêng tư (Phase 4 – phát hành Flutter có `AuthNetworkImage` cho mọi thiết bị ADMIN/ORGANIZER **trước** khi đổi URL ảnh) và QR động (Phase 5 – backend chỉ cấp `qr_secret` sau khi bật `app.qr.issue-secrets`, tức là sau khi app QR động đã tới tay người dùng).
4. **Thay đổi hành vi có công tắc cấu hình** (feature flag) khi có rủi ro: `app.checkin.allow-manual-code`, `app.migration.harden-tickets`…
5. **Không xóa dữ liệu**: hủy vé chuyển sang *soft-cancel*, migration chỉ thêm cột/bảng.
6. Mỗi Phase làm trên nhánh riêng, commit riêng → lỗi thì `git revert` đúng Phase đó, **kèm khôi phục dữ liệu** (dump DB + file) theo Phụ lục B nếu Phase đó có migration.

---

## Lộ trình tổng quan

| Phase | Nội dung chính | Cơ chế đạt được | Rủi ro phá vỡ | Phần Flutter |
|---|---|---|---|---|
| 0 | `.gitignore`, tách secret, đổi secret, test nền | (nền tảng) | Thấp | Không |
| 1 | Validation DTO, handler lỗi, upload an toàn | Kiểm tra đầu vào | Thấp | Sửa validator form đăng ký |
| 2 | `AuditService`, bảng `audit_logs`, file `audit.log` | Log login/đặt vé/check-in | Thấp | (Tùy chọn) màn xem log |
| 3 | BCrypt cost 12, JWT revoke, logout, rate limit | BCrypt, JWT | Trung bình (phải đăng nhập lại 1 lần) | Gọi API logout |
| 4 | Phân công organizer theo sự kiện, `@PreAuthorize`, ảnh check-in riêng tư, CORS | RBAC, Spring Security, IDOR | Trung bình | Ảnh có header, chọn organizer |
| 5 | Mã vé 60-bit, QR động ký HMAC, soft-cancel, gom logic check-in | QR duy nhất, trạng thái vé, Replay, Double check-in | Trung bình | QR tự làm mới 30s |
| 6 | Tùy chọn Keystore, chặn backup, logout chuẩn | Secure Storage, Keystore | Thấp | Có |
| 7 | HTTPS backend + MySQL SSL + Flutter tin CA | HTTPS/TLS | Trung bình (đổi URL) | Có |
| 8 | Bộ test bảo mật, bảng nghiệm thu | Chứng minh 100% | – | – |

---

## Checklist hồi quy (chạy sau mỗi Phase)

| Mã | Kịch bản | Kết quả mong đợi |
|---|---|---|
| R1 | Đăng ký tài khoản USER mới | 201, đăng nhập được |
| R2 | Đăng nhập 3 role USER / ORGANIZER / ADMIN | Vào đúng màn hình `/home`, `/organizer`, `/admin` |
| R3 | USER xem danh sách + chi tiết sự kiện | Hiển thị ảnh sự kiện |
| R4 | USER đặt vé | Nhận vé, hiện QR trong “Vé của tôi” |
| R5 | USER đặt lại cùng sự kiện | Báo `ALREADY_REGISTERED` |
| R6 | USER hủy vé trong hạn | Vé biến mất khỏi danh sách, slot được trả lại |
| R7 | ORGANIZER chọn sự kiện → quét QR → xem thông tin → chụp ảnh → xác nhận | Check-in thành công |
| R8 | Quét lại cùng vé | Báo `TICKET_ALREADY_CHECKED_IN` |
| R9 | ORGANIZER nhập mã tay | Vẫn hoạt động (khi `allow-manual-code=true`) với vé **chưa có `qr_secret`**; từ Phase 5, vé đã nâng cấp chỉ nhận QR động – nhập tay trả `QR_INVALID` |
| R10 | ADMIN tạo / sửa / xóa sự kiện, upload ảnh | Thành công |
| R11 | ADMIN tạo user ORGANIZER, khóa/mở user | Thành công; user bị khóa không đăng nhập được |
| R12 | ADMIN xem lịch sử check-in (có ảnh) | Hiển thị đủ, ảnh tải được |
| R13 | ORGANIZER xem lịch sử check-in gần đây, danh sách người tham dự | Hiển thị đủ |
| R14 | Đăng xuất ở cả 3 role | Về màn đăng nhập |

> Khuyến nghị: tự động hóa R1–R13 bằng test MockMvc ở Phase 0 (mục 0.6) để chạy `mvn test` sau mỗi Phase.

---

## Phase 0 – Chuẩn bị, dọn repo, tách secret

**Mục tiêu:** không còn secret/dữ liệu cá nhân trong git, có lưới an toàn test trước khi sửa.

### 0.1 Tạo nhánh

```bash
git checkout -b feature/security-hardening
```

### 0.2 Tạo `.gitignore` ở thư mục gốc

```gitignore
# Backend
backend/target/
backend/uploads/
backend/private-uploads/
backend/logs/
backend/secrets.properties
backend/secrets-*.properties
/secrets.properties
/secrets-*.properties
/uploads/
/private-uploads/
/logs/
backend/certs/*.p12
backend/certs/*.jks
*.env

# Flutter / Android
event_ticket_app/android/key.properties
event_ticket_app/android/app/*.jks
event_ticket_app/assets/certs/*-key.pem
```

Gỡ khỏi index (file trên ổ đĩa **vẫn giữ nguyên**):

```bash
git rm -r --cached backend/target backend/uploads
```

`application.properties` vẫn được commit, vì sau bước 0.3 file này không còn chứa secret.

> ⚠️ **Không mất ảnh khi cập nhật máy khác:** trên máy (hoặc server) đang có bản checkout cũ, `git pull` commit này sẽ **xóa** các file trong `backend/uploads/` vốn được git theo dõi, trong khi DB vẫn trỏ tới URL `/uploads/...`. Trước khi pull hãy sao lưu thư mục:
> Chỉ `git pull` khi đã có **bản sao lưu mới, được kiểm tra từng file** (sao chép lỗi → script dừng, không pull):
> ```powershell
> $ErrorActionPreference = 'Stop'                                   # lỗi sao chép / đọc file → dừng ngay
> $src = (Resolve-Path backend\uploads).Path
> $bk  = Join-Path $env:TEMP ("eventqr-uploads-" + (Get-Date -Format yyyyMMdd-HHmmss))   # thư mục MỚI mỗi lần
> Copy-Item -Recurse $src $bk
> foreach ($f in Get-ChildItem -Recurse -File $src) {               # so hash từng file với bản sao
>   $copy = Join-Path $bk $f.FullName.Substring($src.Length)
>   if (-not (Test-Path $copy) -or (Get-FileHash $f.FullName).Hash -ne (Get-FileHash $copy).Hash) {
>     throw "Sao lưu không khớp: $($f.FullName) – KHÔNG pull"
>   }
> }
> git pull
> if ($LASTEXITCODE -ne 0) { throw "git pull thất bại – bản sao lưu vẫn ở $bk" }
> New-Item -ItemType Directory -Force backend\uploads | Out-Null   # pull có thể xóa luôn thư mục
> Copy-Item -Recurse -Force (Join-Path $bk '*') backend\uploads\
> ```
> Từ commit này trở đi, `backend/uploads/` bị `.gitignore` nên git không động tới nữa.

> ⚠️ Mật khẩu DB, JWT secret và ảnh check-in vẫn còn trong **lịch sử git**. Vì vậy bước 0.4 (đổi secret) là bắt buộc. Nếu repo đã/đang public, cân nhắc xóa lịch sử bằng `git filter-repo --path backend/uploads --invert-paths` (thao tác ghi đè lịch sử, cần force-push, chỉ làm khi bạn chắc chắn).

### 0.3 Tách cấu hình, đưa secret ra ngoài

**`backend/src/main/resources/application.properties`** (commit được, không chứa secret):

```properties
spring.config.import=optional:file:./secrets.properties
spring.profiles.default=dev

spring.datasource.url=${DB_URL:jdbc:mysql://localhost:3306/event_ticket_db?serverTimezone=Asia/Ho_Chi_Minh&createDatabaseIfNotExist=true&allowPublicKeyRetrieval=true&useSSL=false}
spring.datasource.username=${DB_USERNAME}
spring.datasource.password=${DB_PASSWORD}

spring.jpa.hibernate.ddl-auto=update
spring.jpa.open-in-view=false

server.port=8080

app.jwt.secret=${JWT_SECRET}
app.jwt.expiration-ms=${JWT_EXPIRATION_MS:86400000}

app.upload.dir=./uploads
spring.servlet.multipart.max-file-size=5MB
spring.servlet.multipart.max-request-size=6MB
```

> Các bí mật (`DB_USERNAME`, `DB_PASSWORD`, `JWT_SECRET`, `ADMIN_INITIAL_PASSWORD`) được đưa tới đích **nguyên văn** qua `config/LiteralPropertyReader` (`JwtUtil`, `DataSeeder`, `LiteralDataSourceCredentials`) – Spring không thay `${...}` hay đánh giá `#{...}` bên trong. Vì vậy mỗi dòng bí mật ở trên phải là **đúng một bí danh** `${TEN}`/`${TEN:mac_dinh}`; khi thêm bí mật mới ở các Phase sau, đọc bằng `LiteralPropertyReader` thay vì `@Value`.

> `spring.jpa.open-in-view=false`: chỉ bật nếu đã chạy R1–R14 không lỗi `LazyInitializationException`. Nếu có lỗi, để `true` và xử lý sau ở Phase 4 (khi gom logic vào service có `@Transactional`).

**`application-dev.properties`**:

```properties
spring.jpa.show-sql=true
springdoc.api-docs.enabled=true
springdoc.swagger-ui.enabled=true
```

**`application-prod.properties`**:

```properties
spring.jpa.show-sql=false
spring.jpa.hibernate.ddl-auto=validate
springdoc.api-docs.enabled=false
springdoc.swagger-ui.enabled=false
server.error.include-message=never
```

**`backend/secrets.example.properties`** (commit file mẫu này, còn `secrets.properties` thật thì bị ignore):

```properties
DB_USERNAME=eventqr_app
DB_PASSWORD=doi_mat_khau_manh
JWT_SECRET=dan_chuoi_base64_48_byte_vao_day
ADMIN_INITIAL_PASSWORD=
```

### 0.4 Đổi secret đã lộ

1. Sinh JWT secret mới (chọn một trong hai):
   ```bash
   openssl rand -base64 48            # Git Bash
   ```
   ```powershell
   $b = New-Object byte[] 48; [Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($b); [Convert]::ToBase64String($b)
   ```
2. Tạo user MySQL riêng, **không dùng root**, chỉ có quyền trên DB của app:
   ```sql
   -- <backend_host>: 'localhost' nếu backend chạy cùng máy MySQL, khác máy thì IP/hostname của máy backend
   CREATE USER 'eventqr_app'@'<backend_host>' IDENTIFIED BY '<mat_khau_manh>';
   GRANT SELECT, INSERT, UPDATE, DELETE, CREATE, ALTER, INDEX, REFERENCES
     ON `event\_ticket\_db`.* TO 'eventqr_app'@'<backend_host>';   -- tên DB trong DB_URL; escape `_`/`%` (ký tự đại diện trong GRANT)
   FLUSH PRIVILEGES;
   ALTER USER 'root'@'localhost' IDENTIFIED BY '<mat_khau_root_moi>';
   ```
3. Điền vào `backend/secrets.properties`.

### 0.5 Dọn dẹp nhỏ

- Xóa `backend/src/main/java/Hash.java` (tiện ích băm `123456`, không nên nằm trong jar).
- Sửa các chuỗi tiếng Việt bị mã hóa 2 lần (`JwtAccessDeniedHandler`, `JwtAuthenticationEntryPoint`, `GlobalExceptionHandler`, `AuthService`, các DTO…). `spring-boot-starter-parent` đã đặt sẵn `UTF-8`, nên lỗi nằm ở nội dung file chứ không ở cấu hình.
- Ghim `<lombok.version>1.18.46</lombok.version>` trong `pom.xml`, vì Lombok 1.18.30 mặc định của Spring Boot 3.2.4 không biên dịch được trên JDK 23.
- Khai báo Lombok trong `maven-compiler-plugin` → `annotationProcessorPaths` (từ JDK 23 javac không tự tìm annotation processor trên classpath) và ghim `<byte-buddy.version>1.17.5</byte-buddy.version>` (Byte Buddy 1.14.12 của Boot 3.2.4 chỉ hỗ trợ tới Java 22 → Mockito inline mock lỗi trên JDK 23). Kiểm tra: `mvn clean test` xanh trên cả JDK 21 và JDK 23.

### 0.6 Lưới an toàn test

`pom.xml` thêm:

```xml
<dependency>
    <groupId>com.h2database</groupId>
    <artifactId>h2</artifactId>
    <scope>test</scope>
</dependency>
```

**Không** khai báo H2 bằng `spring.datasource.*`: biến môi trường `SPRING_DATASOURCE_URL`/`..._USERNAME`/`..._PASSWORD` (hay `spring.datasource.hikari.*`) trên máy dev được ưu tiên hơn file profile và sẽ cho `create-drop` chạy thẳng vào MySQL thật. Test tự tạo DataSource H2 – khi đã có bean DataSource, Spring Boot bỏ qua mọi cấu hình `spring.datasource.*`:

```java
// src/test/java/com/eventqr/backend/TestDataSourceConfig.java
@TestConfiguration(proxyBeanMethods = false)
public class TestDataSourceConfig {
    @Bean @Primary
    public DataSource testDataSource() {
        return new SimpleDriverDataSource(new org.h2.Driver(),
                "jdbc:h2:mem:eventqr;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1", "sa", "");
    }
}
```

Kèm một test khẳng định URL kết nối bắt đầu bằng `jdbc:h2:mem:` (`TestDatabaseIsolationTest`).

`src/test/resources/application-test.properties`:

```properties
spring.jpa.hibernate.ddl-auto=create-drop
# khóa ngẫu nhiên mỗi lần chạy – JwtUtil từ chối mọi khóa đã công khai trong repo.
# Phải là MỘT bí danh trọn vẹn: khóa được đọc nguyên văn (LiteralPropertyReader), không ghép placeholder.
app.jwt.secret=${random.uuid}
app.admin.initial-password=Admin@12345
```

Khung test (đăng nhập thật để lấy token, vì controller cần `CustomUserDetails`):

```java
@SpringBootTest
@Import(TestDataSourceConfig.class)   // bắt buộc: H2 cô lập, không phụ thuộc biến môi trường
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SecurityRegressionTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper om;

    String login(String email, String pwd) throws Exception {
        String body = om.writeValueAsString(Map.of("email", email, "password", pwd));
        String res = mvc.perform(post("/api/auth/login").contentType(APPLICATION_JSON).content(body))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return om.readTree(res).get("token").asText();
    }

    @Test void anonymousIsRejected() throws Exception {
        mvc.perform(get("/api/events")).andExpect(status().isUnauthorized());
    }

    @Test void adminCanListUsers() throws Exception {
        String t = login("admin@gmail.com", "Admin@12345");
        mvc.perform(get("/api/admin/users").header("Authorization", "Bearer " + t))
           .andExpect(status().isOk());
    }
    // Bổ sung dần các ca R1–R13 và các ca bảo mật ở Phase 8.
}
```

**Chốt chặn khởi động (Phase 0):** `JwtUtil` từ chối `JWT_SECRET` < 32 byte hoặc trùng khóa đã công khai (so SHA-256); `ProfileSafetyGuard` (EnvironmentPostProcessor) từ chối bật `prod` cùng `dev`/`test` (xét profile active, hoặc `spring.profiles.default` khi không có active); `DataSeeder` chặn mọi ADMIN (kể cả đang khóa) còn dùng `admin123` ở prod. JWT mang claim `pst` = HMAC(khóa ký, hash mật khẩu) → đổi/xoay mật khẩu (kể cả `ADMIN_RESET_PASSWORD`) làm mọi token cũ của tài khoản đó mất hiệu lực (Phase 3 bổ sung `token_version` cho logout). Cột `users.password` và `users.is_active` là `updatable=false`: **chỉ** đổi qua `UserRepository.updatePassword` / `toggleActive` (UPDATE đúng một cột) để một `save()` đang cầm bản `User` cũ không hoàn tác việc xoay mật khẩu hay khóa tài khoản – các Phase sau (đổi mật khẩu 3.f, `token_version`…) phải theo cùng quy tắc này. `ProfileSafetyGuard` từ chối tên profile không viết thường chuẩn (`PROD`, ` prod`…): tùy hệ thống tệp, Spring có thể nạp hoặc bỏ qua file cấu hình tương ứng. Cột thời gian thống nhất `DATETIME(6)` (schema.sql = script nâng cấp = Hibernate) và `EventService` làm tròn `startTime/endTime` về micro giây (nửa lên, giống MySQL) trước khi kiểm tra `end > start`.

**Kiểm tra Phase 0:** `mvn spring-boot:run` khởi động được với `secrets.properties`, chạy R1–R14 OK, `git status` không còn `target/`, `uploads/`.

---

## Phase 1 – Xử lý lỗi & kiểm tra dữ liệu đầu vào

**Mục tiêu:** mọi đầu vào sai trả **400** (không còn 500), upload chỉ nhận ảnh thật.

### 1.1 Bổ sung `ErrorCode` (chỉ thêm, không sửa mã cũ)

```java
TOO_MANY_ATTEMPTS(HttpStatus.TOO_MANY_REQUESTS, "Bạn thử sai quá nhiều lần. Vui lòng thử lại sau 15 phút."),
WEAK_PASSWORD(HttpStatus.BAD_REQUEST, "Mật khẩu phải từ 8 ký tự, gồm cả chữ và số."),
WRONG_PASSWORD(HttpStatus.BAD_REQUEST, "Mật khẩu hiện tại không đúng."),
USER_NOT_FOUND(HttpStatus.NOT_FOUND, "Không tìm thấy người dùng."),
NOT_EVENT_STAFF(HttpStatus.FORBIDDEN, "Bạn không được phân công cho sự kiện này."),
QR_INVALID(HttpStatus.BAD_REQUEST, "Mã QR không hợp lệ hoặc đã bị chỉnh sửa."),
QR_EXPIRED(HttpStatus.BAD_REQUEST, "Mã QR đã hết hạn. Yêu cầu khách mở lại vé trên ứng dụng."),
TICKET_CANCELLED(HttpStatus.CONFLICT, "Vé đã bị hủy."),
TICKET_CANNOT_CANCEL(HttpStatus.CONFLICT, "Vé đã check-in, không thể hủy."),
CHECKIN_CLOSED(HttpStatus.CONFLICT, "Sự kiện đã kết thúc, không thể check-in."),
INVALID_FILE_TYPE(HttpStatus.BAD_REQUEST, "Chỉ chấp nhận ảnh JPEG hoặc PNG."),
FILE_TOO_LARGE(HttpStatus.PAYLOAD_TOO_LARGE, "Tệp vượt quá dung lượng cho phép (5MB)."),
FILE_NOT_FOUND(HttpStatus.NOT_FOUND, "Không tìm thấy tệp."),
```

Thay các `throw new RuntimeException(...)` bằng `AppException`:
- `AdminService.createUser`: `"INVALID_ROLE"` → `ErrorCode.INVALID_ROLE`
- `AdminService.toggleUserLock`: `VALIDATION_ERROR` → `USER_NOT_FOUND`
- `FileStorageService`: `"PHOTO_REQUIRED"` → `ErrorCode.PHOTO_REQUIRED`, lỗi định dạng → `INVALID_FILE_TYPE`

### 1.2 `GlobalExceptionHandler` – đủ các loại lỗi, giữ định dạng cũ

```java
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    private ResponseEntity<Map<String, Object>> body(HttpStatus status, String code, String message) {
        Map<String, Object> b = new HashMap<>();
        b.put("success", false);
        b.put("errorCode", code);
        b.put("message", message);
        b.put("timestamp", LocalDateTime.now().toString());
        return new ResponseEntity<>(b, status);
    }

    @ExceptionHandler(AppException.class)
    public ResponseEntity<Map<String, Object>> handleApp(AppException ex) {
        ErrorCode c = ex.getErrorCode();
        return body(c.getStatus(), c.name(), ex.getMessage());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Map<String, Object>> handleValidation(MethodArgumentNotValidException ex) {
        String msg = ex.getBindingResult().getFieldErrors().stream()
                .map(FieldError::getDefaultMessage).findFirst()
                .orElse(ErrorCode.VALIDATION_ERROR.getMessage());
        return body(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", msg);
    }

    @ExceptionHandler({ ConstraintViolationException.class, HandlerMethodValidationException.class,
            MethodArgumentTypeMismatchException.class, MissingServletRequestParameterException.class,
            MissingServletRequestPartException.class, HttpMessageNotReadableException.class,
            IllegalArgumentException.class })
    public ResponseEntity<Map<String, Object>> handleBadRequest(Exception ex) {
        return body(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", ErrorCode.VALIDATION_ERROR.getMessage());
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<Map<String, Object>> handleTooLarge(MaxUploadSizeExceededException ex) {
        return body(HttpStatus.PAYLOAD_TOO_LARGE, "FILE_TOO_LARGE", ErrorCode.FILE_TOO_LARGE.getMessage());
    }

    // BẮT BUỘC trước khi dùng @PreAuthorize (Phase 4): nếu không, AccessDeniedException
    // rơi vào handler Exception bên dưới và trả 500 thay vì 403.
    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<Map<String, Object>> handleDenied(AccessDeniedException ex) {
        return body(HttpStatus.FORBIDDEN, "FORBIDDEN", ErrorCode.FORBIDDEN.getMessage());
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<Map<String, Object>> handleGeneral(Exception ex) {
        log.error("Unhandled exception", ex);          // thay cho ex.printStackTrace()
        return body(HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_ERROR", ErrorCode.INTERNAL_ERROR.getMessage());
    }
}
```

### 1.3 Ràng buộc DTO

| DTO | Thêm ràng buộc |
|---|---|
| `RegisterRequest` | `email`: `@Size(max=150)`; `password`: `@Pattern(regexp="^(?=.*[A-Za-z])(?=.*\\d).{8,72}$", message="Mật khẩu phải từ 8–72 ký tự, gồm cả chữ và số")`; `phone`: `@Pattern(regexp="^$\|^(\\+84\|0)\\d{9,10}$")`; `dob`: `@Past` |
| `LoginRequest` | `email`: `@Email @Size(max=150)`; `password`: chỉ `@Size(max=1024)` (chặn body quá lớn) – **không** giới hạn 72: đăng ký/tạo user cũ chấp nhận mật khẩu dài hơn, giới hạn ở đây sẽ khóa ngoài các tài khoản đó trước khi BCrypt kịp kiểm tra |
| `UserCreateRequest` | `name`: `@Size(max=100)`; `password`: cùng `@Pattern` như đăng ký; `role`: `@Pattern(regexp="USER\|ORGANIZER")` |
| `ProfileUpdateRequest` | `name`: `@Size(max=100)`; `phone`: như trên; `dob`: `@Past` → **và thêm `@Valid` ở `UserController.updateMyProfile`** |
| `EventRequest` | `title`: `@Size(max=200)`; `description`: `@Size(max=5000)`; `location`: `@Size(max=255)`; `imageUrl`: `@Size(max=500) @Pattern(regexp="^$\|^/uploads/[A-Za-z0-9._/-]+$\|^https://\\S+$")`; `capacity`: `@Max(100000)`; `cancelDeadlineHours`: `@Min(0) @Max(720)`; `status`: `@Pattern(regexp="(?i)OPEN\|CLOSED")` |
| `CheckInRequest` | `ticketCode`: `@Size(max=200) @Pattern(regexp="^[A-Za-z0-9._-]+$")` |

> Ràng buộc mật khẩu mới chỉ áp dụng cho **mật khẩu tạo mới** (đăng ký, admin tạo user, đổi mật khẩu ở Phase 3). Tài khoản cũ vẫn đăng nhập bình thường. `.{8,72}` đếm **ký tự**, còn BCrypt cắt ở **72 byte UTF-8** (tiếng Việt có dấu 2–3 byte/ký tự) → ở cả ba chỗ tạo mật khẩu, service kiểm tra thêm `newPassword.getBytes(UTF_8).length <= 72`, không đạt thì `WEAK_PASSWORD` (gom vào một hàm `PasswordPolicy.validateNew(String)` dùng chung). Ở Flutter, sửa validator trong `register_screen.dart` (và form tạo user của admin) theo cùng quy tắc để báo lỗi sớm.

Với `imageUrl`, trong `EventService` kiểm tra thêm `!imageUrl.contains("..")`.

### 1.4 Giới hạn phân trang (kẹp giá trị, không trả lỗi → không phá client)

```java
public final class Pages {
    public static PageRequest of(int page, int size, Sort sort) {
        return PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100), sort);
    }
}
```

Dùng ở `EventService.getOpenEvents`, `AdminService.getAllCheckIns`, `AdminService.getCheckInsByEvent`.

### 1.5 Upload an toàn: kiểm tra magic bytes, tự đặt đuôi file

```java
private static String detectExtension(MultipartFile file) {
    try (InputStream in = file.getInputStream()) {
        byte[] h = in.readNBytes(8);
        if (h.length >= 3 && (h[0] & 0xFF) == 0xFF && (h[1] & 0xFF) == 0xD8 && (h[2] & 0xFF) == 0xFF) return ".jpg";
        if (h.length >= 8 && (h[0] & 0xFF) == 0x89 && h[1] == 'P' && h[2] == 'N' && h[3] == 'G') return ".png";
        return null;
    } catch (IOException e) {
        return null;
    }
}

/**
 * Magic bytes chỉ xác nhận vài byte đầu: file cụt/hỏng có header đúng vẫn lọt và lưu ảnh không mở được.
 * Giải mã thật bằng ImageIO, có giới hạn: đọc kích thước từ header TRƯỚC (chặn "bom" kích thước khai báo
 * 100000×100000 mà không cấp phát gì), coi mọi CẢNH BÁO giải mã là lỗi (JPEG cụt chỉ phát cảnh báo
 * "Premature end of JPEG file" chứ không ném exception).
 */
private static final long MAX_PIXELS = 40_000_000L;

private static boolean decodesCleanly(MultipartFile file, String ext) {
    // Đóng CẢ stream gốc: ImageInputStream không đóng InputStream bên dưới → giữ handle file tạm (Windows không xóa được)
    try (InputStream raw = file.getInputStream(); ImageInputStream in = ImageIO.createImageInputStream(raw)) {
        Iterator<ImageReader> it = ImageIO.getImageReadersByFormatName(".png".equals(ext) ? "png" : "jpeg");
        if (in == null || !it.hasNext()) return false;
        ImageReader r = it.next();
        boolean[] warned = {false};
        try {
            r.setInput(in, true, true);
            r.addIIOReadWarningListener((src, msg) -> warned[0] = true);
            long px = (long) r.getWidth(0) * r.getHeight(0);
            if (px <= 0 || px > MAX_PIXELS) return false;
            return r.read(0) != null && !warned[0];
        } finally {
            r.dispose();
        }
    } catch (IOException | RuntimeException e) {
        return false;
    }
}

// trong storeFile(...)
String ext = detectExtension(file);
if (ext == null || !decodesCleanly(file, ext)) throw new AppException(ErrorCode.INVALID_FILE_TYPE);
// Test từ chối: file .txt đổi đuôi .jpg; JPEG/PNG bị cắt nửa (header đúng); JPEG/PNG hỏng ở giữa;
// PNG khai báo 100000×100000 (đã thử trên JDK 23: cả bốn loại bị từ chối, ảnh hợp lệ được nhận).
String name = UUID.randomUUID() + ext;               // bỏ hẳn originalFilename
Path target = dir.resolve(name).normalize();
if (!target.startsWith(dir)) throw new AppException(ErrorCode.INVALID_FILE_TYPE);
Files.copy(file.getInputStream(), target);
```

**Kiểm tra Phase 1:** R1–R14 + gửi `phone` dài 50 ký tự → 400; `?size=100000` → tối đa 100 phần tử; upload file `.html` đổi tên thành `.png` → 400.

---

## Phase 2 – Ghi log truy vết (Audit log)

**Mục tiêu:** mọi lần đăng nhập (thành công/thất bại), đặt/hủy vé, check-in (thành công/thất bại) được lưu **vào DB** và **vào file `logs/audit.log`**.

### 2.1 Enum hành động

```java
public enum AuditAction {
    LOGIN_SUCCESS, LOGIN_FAILED, LOGIN_LOCKED, LOGIN_RATE_LIMITED, LOGOUT, REGISTER, PASSWORD_CHANGED,
    BOOKING_CREATED, BOOKING_FAILED, BOOKING_CANCELLED,
    TICKET_VERIFY_FAILED, CHECKIN_SUCCESS, CHECKIN_FAILED,
    USER_CREATED, USER_LOCK_TOGGLED, EVENT_CREATED, EVENT_UPDATED, EVENT_DELETED,
    ACCESS_DENIED
}
```

### 2.2 Entity `AuditLog`

```java
@Entity
@Table(name = "audit_logs", indexes = {
        @Index(name = "idx_audit_action_time", columnList = "action, created_at"),
        @Index(name = "idx_audit_actor", columnList = "actor_id"),
        @Index(name = "idx_audit_target", columnList = "target_type, target_id")
})
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class AuditLog {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    // varchar thay vì ENUM của MySQL để sau này thêm hành động mới không phải ALTER bảng
    @Enumerated(EnumType.STRING) @Column(nullable = false, columnDefinition = "varchar(40)") private AuditAction action;
    @Column(nullable = false, length = 10) private String result;          // SUCCESS | FAILURE
    @Column(name = "actor_id") private Long actorId;
    @Column(name = "actor_email", length = 150) private String actorEmail;
    @Column(name = "target_type", length = 30) private String targetType;  // USER | EVENT | TICKET
    @Column(name = "target_id") private Long targetId;
    @Column(name = "error_code", length = 50) private String errorCode;
    @Column(length = 1000) private String details;
    @Column(length = 45) private String ip;
    @Column(name = "user_agent", length = 255) private String userAgent;
    @Column(name = "created_at", nullable = false, updatable = false) private LocalDateTime createdAt;
    @PrePersist void onCreate() { if (createdAt == null) createdAt = LocalDateTime.now(); }
}
```

`AuditLogRepository extends JpaRepository<AuditLog, Long>` với `Page<AuditLog> findAllByOrderByCreatedAtDesc(Pageable)` và `Page<AuditLog> findByActionOrderByCreatedAtDesc(AuditAction, Pageable)`.

### 2.3 `AuditService`: không bao giờ làm hỏng nghiệp vụ

Hai quy tắc thiết kế:
- **Thất bại** được ghi ngay, **độc lập** với transaction nghiệp vụ, nên vẫn còn log kể cả khi transaction đó rollback.
- **Thành công** được ghi **sau khi commit** (`afterCommit`), nên không có chuyện log báo “thành công” trong khi DB đã rollback.
- File `logs/audit.log` được ghi **đồng bộ** (luôn có). Bản ghi DB đi qua **một luồng ghi riêng với hàng đợi giới hạn**: luồng nghiệp vụ đang giữ kết nối không bao giờ phải chờ kết nối thứ hai từ pool (ghi `REQUIRES_NEW` ngay trên luồng nghiệp vụ sẽ làm N request đồng thời cùng chờ kết nối tới khi pool hết hạn), và audit dùng tối đa **một** kết nối.

Mọi lỗi khi ghi log đều bị nuốt và chỉ ghi ra file, không ném ra ngoài.

```java
@Service
public class AuditService {
    private static final Logger AUDIT = LoggerFactory.getLogger("AUDIT");
    private final AuditLogRepository repo;
    private final TransactionTemplate tx;
    /** Một luồng, hàng đợi 10 000 bản ghi: đầy thì bỏ bản ghi DB (file log đã có), không chặn request. */
    private final ThreadPoolExecutor writer = new ThreadPoolExecutor(1, 1, 0, TimeUnit.MILLISECONDS,
            new ArrayBlockingQueue<>(10_000), r -> { Thread t = new Thread(r, "audit-writer"); t.setDaemon(true); return t; });

    public AuditService(AuditLogRepository repo, PlatformTransactionManager tm) {
        this.repo = repo;
        this.tx = new TransactionTemplate(tm);        // luồng ghi không có transaction nào khác → giao dịch riêng
    }

    @PreDestroy
    void shutdown() throws InterruptedException {
        writer.shutdown();                             // ghi nốt hàng đợi khi tắt app
        writer.awaitTermination(5, TimeUnit.SECONDS);
    }

    public void success(AuditAction a, User actor, String targetType, Long targetId, String details) {
        AuditLog e = build(a, "SUCCESS", actor, null, targetType, targetId, null, details);
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override public void afterCommit() { persist(e); }
            });
        } else {
            persist(e);
        }
    }

    public void failure(AuditAction a, User actor, String emailIfNoActor, String targetType, Long targetId,
                        String errorCode, String details) {
        persist(build(a, "FAILURE", actor, emailIfNoActor, targetType, targetId, errorCode, details));
    }

    private AuditLog build(AuditAction a, String result, User actor, String email, String tType, Long tId,
                           String code, String details) {
        HttpServletRequest req = currentRequest();
        return AuditLog.builder()
                .action(a).result(result)
                .actorId(actor != null ? actor.getId() : null)
                .actorEmail(clean(actor != null ? actor.getEmail() : email, 150))
                .targetType(tType).targetId(tId).errorCode(code)
                .details(clean(details, 1000))
                .ip(req != null ? req.getRemoteAddr() : null)
                .userAgent(req != null ? clean(req.getHeader("User-Agent"), 255) : null)
                .createdAt(LocalDateTime.now())   // thời điểm SỰ KIỆN, không phải lúc luồng ghi lưu (hàng đợi có thể trễ)
                .build();
    }

    private void persist(AuditLog e) {
        AUDIT.info("action={} result={} actorId={} actor={} target={}:{} code={} ip={} details={}",
                e.getAction(), e.getResult(), e.getActorId(), e.getActorEmail(),
                e.getTargetType(), e.getTargetId(), e.getErrorCode(), e.getIp(), e.getDetails());
        try {
            writer.execute(() -> {                     // IP/User-Agent đã lấy ở build() trên luồng request
                try {
                    tx.executeWithoutResult(s -> repo.save(e));
                } catch (Exception ex) {
                    AUDIT.error("audit_db_write_failed action={}", e.getAction(), ex);
                }
            });
        } catch (RejectedExecutionException ex) {
            AUDIT.error("audit_db_queue_full action={}", e.getAction());   // nội dung đã nằm trong audit.log
        }
    }

    // Chống log injection (xuống dòng giả mạo) + cắt độ dài
    private static String clean(String s, int max) {
        if (s == null) return null;
        String v = s.replaceAll("[\\r\\n\\t]", "_");
        return v.length() > max ? v.substring(0, max) : v;
    }

    private static HttpServletRequest currentRequest() {
        return RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes sra
                ? sra.getRequest() : null;
    }
}
```

> **Không bao giờ log**: mật khẩu, JWT, `qrSecret`, chữ ký QR. Chỉ log `ticketCode`, id, mã lỗi.
> Khi chạy sau reverse proxy (Phase 7), đặt `server.forward-headers-strategy=native` để `getRemoteAddr()` trả về IP thật của client.

### 2.4 Gắn log vào nghiệp vụ

Mẫu chung cho service có `@Transactional`:

```java
@Transactional
public TicketResponse book(Long eventId, User me) {
    try {
        TicketResponse r = doBook(eventId, me.getId());      // logic cũ chuyển vào doBook
        audit.success(AuditAction.BOOKING_CREATED, me, "EVENT", eventId, "ticketId=" + r.getTicketId());
        return r;
    } catch (AppException e) {
        audit.failure(AuditAction.BOOKING_FAILED, me, null, "EVENT", eventId, e.getErrorCode().name(), null);
        throw e;
    }
}
```

| Vị trí | Ghi log |
|---|---|
| `AuthService.register` | `REGISTER` |
| `AuthService.login` | `LOGIN_SUCCESS` / `LOGIN_FAILED` / `LOGIN_LOCKED` / `LOGIN_RATE_LIMITED` (xem 3.4) |
| `AuthService.logout`, `changePassword` | `LOGOUT`, `PASSWORD_CHANGED` |
| `BookingService.book` / `cancelTicket` | `BOOKING_CREATED` / `BOOKING_FAILED` / `BOOKING_CANCELLED` |
| `TicketService.verifyTicket` | `TICKET_VERIFY_FAILED` (chỉ log thất bại để tránh spam) |
| `CheckInService` | `CHECKIN_SUCCESS` (details: `manual=true/false`, `photo=...`) / `CHECKIN_FAILED` |
| `AdminService`, `EventService` | `USER_CREATED`, `USER_LOCK_TOGGLED`, `EVENT_*` |
| `JwtAccessDeniedHandler` | `ACCESS_DENIED` (details: method + URI), giúp phát hiện dò IDOR |

Controller truyền `userDetails.getUser()` (đối tượng `User`) xuống service thay cho `getId()`. Đây là thay đổi chữ ký nội bộ, API không đổi.

### 2.5 File log: `src/main/resources/logback-spring.xml`

```xml
<configuration>
  <include resource="org/springframework/boot/logging/logback/defaults.xml"/>
  <include resource="org/springframework/boot/logging/logback/console-appender.xml"/>
  <property name="LOG_DIR" value="${LOG_DIR:-./logs}"/>

  <appender name="APP_FILE" class="ch.qos.logback.core.rolling.RollingFileAppender">
    <file>${LOG_DIR}/app.log</file>
    <rollingPolicy class="ch.qos.logback.core.rolling.SizeAndTimeBasedRollingPolicy">
      <fileNamePattern>${LOG_DIR}/app.%d{yyyy-MM-dd}.%i.log.gz</fileNamePattern>
      <maxFileSize>20MB</maxFileSize>
      <maxHistory>30</maxHistory>
      <totalSizeCap>1GB</totalSizeCap>
    </rollingPolicy>
    <encoder><pattern>${FILE_LOG_PATTERN}</pattern></encoder>
  </appender>

  <appender name="AUDIT_FILE" class="ch.qos.logback.core.rolling.RollingFileAppender">
    <file>${LOG_DIR}/audit.log</file>
    <rollingPolicy class="ch.qos.logback.core.rolling.TimeBasedRollingPolicy">
      <fileNamePattern>${LOG_DIR}/audit.%d{yyyy-MM-dd}.log.gz</fileNamePattern>
      <maxHistory>180</maxHistory>
    </rollingPolicy>
    <encoder><pattern>%d{yyyy-MM-dd'T'HH:mm:ss.SSSXXX} %msg%n</pattern></encoder>
  </appender>

  <logger name="AUDIT" level="INFO" additivity="false">
    <appender-ref ref="AUDIT_FILE"/>
    <appender-ref ref="CONSOLE"/>
  </logger>

  <root level="INFO">
    <appender-ref ref="CONSOLE"/>
    <appender-ref ref="APP_FILE"/>
  </root>
</configuration>
```

### 2.6 API xem log cho Admin (tùy chọn nhưng nên có để demo)

`GET /api/admin/audit-logs?action=&page=0&size=20` → `PageResponse<AuditLogResponse>` (đã nằm dưới `/api/admin/**` nên chỉ ADMIN gọi được). Ở Flutter, thêm một tab “Nhật ký” trong `admin_home_screen.dart`.

**Kiểm tra Phase 2:** đăng nhập sai 1 lần → có dòng `LOGIN_FAILED` trong `logs/audit.log` và bảng `audit_logs` (bản ghi DB là bất đồng bộ: trong test dùng Awaitility – `org.awaitility:awaitility`, phiên bản do Spring Boot quản lý – chờ tối đa vài giây); với pool nhỏ (`spring.datasource.hikari.maximum-pool-size=2`) gửi 10 request đặt vé lỗi song song → không request nào chờ tới `connection-timeout`; đặt vé, check-in → có `BOOKING_CREATED`, `CHECKIN_SUCCESS`; chạy R1–R14.

---

## Phase 3 – BCrypt + JWT + chống brute-force

### 3.1 BCrypt cost 12 + tự nâng cấp hash cũ

```java
@Bean
public PasswordEncoder passwordEncoder() { return new BCryptPasswordEncoder(12); }
```

Hash cũ (cost 10) **vẫn đăng nhập được**, vì BCrypt đọc cost từ chính chuỗi hash. Để tự nâng cấp khi user đăng nhập, cho `CustomUserDetailsService` implement thêm `UserDetailsPasswordService`:

```java
@Override
@Transactional
public UserDetails updatePassword(UserDetails details, String newEncodedPassword) {
    User u = ((CustomUserDetails) details).getUser();
    // users.password là updatable=false (Phase 0): save() KHÔNG ghi cột này → UPDATE một cột, và CÓ ĐIỀU KIỆN
    // theo đúng hash login vừa xác thực (details.getPassword()). Nếu mật khẩu vừa được đổi/xoay sau bước kiểm tra
    // nhưng trước bước nâng cấp, UPDATE không khớp dòng nào → KHÔNG ghi đè mật khẩu mới bằng mật khẩu cũ,
    // và hủy lần đăng nhập này (AuthService bắt AuthenticationException → 401 + audit LOGIN_FAILED).
    if (userRepository.replacePasswordIfUnchanged(u.getId(), details.getPassword(), newEncodedPassword) == 0) {
        throw new BadCredentialsException("Mật khẩu vừa thay đổi");
    }
    // Trả về đúng trạng thái đã lưu để token phát hành sau đó mang dấu vân tay của hash mới
    return new CustomUserDetails(userRepository.findById(u.getId()).orElseThrow());
}
```

`UserRepository` (cạnh `updatePassword` của Phase 0):

```java
@Transactional
@Modifying(clearAutomatically = true, flushAutomatically = true)
@Query("UPDATE User u SET u.password = :newHash WHERE u.id = :id AND u.password = :oldHash")
int replacePasswordIfUnchanged(@Param("id") Long id, @Param("oldHash") String oldHash, @Param("newHash") String newHash);
```

Test: đổi hash trong DB giữa lúc `loadUserByUsername` và `updatePassword` (mock/spy service) → đăng nhập trả 401 và DB vẫn giữ hash mới.

### 3.2 JWT: thu hồi được, kiểm tra trạng thái khóa ở mọi request

**a) Thêm cột `tokenVersion` vào `User`:**

```java
@Builder.Default
@Column(name = "token_version", columnDefinition = "int not null default 0", updatable = false) // chỉ đổi qua bumpTokenVersion
private Integer tokenVersion = 0;
```

`UserRepository`:

```java
@Transactional                      // tham gia giao dịch của service nếu có
@Modifying(clearAutomatically = true, flushAutomatically = true)
@Query("update User u set u.tokenVersion = u.tokenVersion + 1 where u.id = :id")
int bumpTokenVersion(@Param("id") Long id);
```

**b) Mở rộng `JwtUtil` hiện có (KHÔNG viết lại):** Phase 0 đã có kiểm tra khóa lúc khởi động (≥ 32 byte, từ chối khóa đã công khai, thời hạn ≥ 1 phút), parser bất biến dùng lại, `parseVerifiedClaims` (xác minh chữ ký một lần) và claim dấu vân tay mật khẩu `pst`. Phase 3 chỉ **thêm**:

```java
private static final String ISSUER = "eventqr-api";
// constructor: this.parser = Jwts.parser().verifyWith(signingKey).requireIssuer(ISSUER).build();

// generateToken(...): thêm vào builder, GIỮ NGUYÊN claim PASSWORD_STAMP_CLAIM
        .issuer(ISSUER)
        .claim("tv", user.getTokenVersion())
```

Giữ cách đọc `JWT_SECRET` hiện tại (byte UTF-8) – đổi sang base64 sẽ làm hỏng khóa đang dùng.

**c) `JwtAuthenticationFilter` kiểm tra khóa tài khoản và `tokenVersion`:**

```java
try {
    String jwt = parseJwt(request);
    Claims claims = jwt == null ? null : jwtUtil.parseVerifiedClaims(jwt);           // xác minh chữ ký MỘT lần
    if (claims != null && SecurityContextHolder.getContext().getAuthentication() == null) {
        userRepository.findByEmail(claims.getSubject())
            .filter(u -> !Boolean.FALSE.equals(u.getIsActive()))                       // bị khóa → không xác thực
            .filter(u -> jwtUtil.isPasswordStampValid(claims, u.getPassword()))        // GIỮ từ Phase 0: đổi/xoay mk (kể cả ADMIN_RESET_PASSWORD) → token cũ vô hiệu
            .filter(u -> Objects.equals(u.getTokenVersion(), claims.get("tv", Integer.class))) // logout / khóa → token cũ vô hiệu
            .ifPresent(u -> {
                CustomUserDetails d = new CustomUserDetails(u);
                var auth = new UsernamePasswordAuthenticationToken(d, null, d.getAuthorities());
                auth.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
                SecurityContextHolder.getContext().setAuthentication(auth);
            });
    }
} catch (Exception e) {
    logger.debug("Bỏ qua token không hợp lệ", e);
}
filterChain.doFilter(request, response);                                              // gọi đúng một lần, ngoài khối try
```

> `tokenVersion` **bổ sung** chứ không thay thế dấu vân tay mật khẩu: `DataSeeder.resetAdminPassword()` chỉ ghi cột `password` (không biết tới `tokenVersion`), nên bỏ claim `pst` sẽ làm token cũ sống sót sau khi xoay mật khẩu lúc khởi động. Khi thêm `tokenVersion`, cho `resetAdminPassword()` gọi thêm `bumpTokenVersion(id)` trong cùng giao dịch.

Request không xác thực được sẽ nhận **401** qua `JwtAuthenticationEntryPoint`. Flutter đã sẵn có xử lý 401: xóa token và về màn đăng nhập.

> ⚠️ Token cũ không có claim `tv` và secret đã đổi, nên **mọi người phải đăng nhập lại một lần**. Đây là hành vi mong muốn.

**d) Khóa user → đá khỏi phiên ngay:** khóa và thu hồi phiên phải nằm trong **một giao dịch** – nếu khóa đã commit mà bước tăng `tokenVersion` lỗi, token cũ sẽ dùng lại được ngay khi tài khoản được mở khóa:

```java
@Transactional   // toggleActive + bumpTokenVersion cùng commit hoặc cùng rollback
public void toggleUserLock(Long id) {
    if (userRepository.toggleActive(id) == 0) throw new AppException(ErrorCode.USER_NOT_FOUND);
    // Tăng ở CẢ khóa lẫn mở khóa: không cần đọc lại trạng thái sau UPDATE, và token phát hành trước lần khóa
    // không bao giờ sống lại (khi mở khóa user chỉ phải đăng nhập lại).
    userRepository.bumpTokenVersion(id);
}
```

Test: cho `bumpTokenVersion` ném lỗi (spy) → `toggleUserLock` lỗi và `is_active` **không** đổi.

**e) API đăng xuất:**

```java
// AuthController
@PostMapping("/logout")
public ResponseEntity<Void> logout(@AuthenticationPrincipal CustomUserDetails me) {
    authService.logout(me.getUser());                // bumpTokenVersion + audit LOGOUT
    return ResponseEntity.noContent().build();
}
```

**Ngay trong Phase 3** (không đợi Phase 4) sửa `SecurityConfig`: hiện `/api/auth/**` đang `permitAll`, nên request không token / token hết hạn tới handler với `me == null` → 500 thay vì 401. Spring Security xét matcher **theo thứ tự**, nên đặt dòng sau **trước** dòng `/api/auth/**`:

```java
.requestMatchers(HttpMethod.POST, "/api/auth/logout").authenticated()   // trước /api/auth/** permitAll
.requestMatchers("/api/auth/**", "/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html").permitAll()
```

> Tăng `tokenVersion` sẽ đăng xuất **mọi thiết bị** của user đó. Với ứng dụng soát vé, đây là hành vi an toàn và chấp nhận được.

**f) Đổi mật khẩu** (để thay `admin123` và cho người dùng tự đổi):

`PUT /api/users/me/password` với body `{currentPassword, newPassword}`. Xử lý trong **một** `@Transactional`:

```java
User u = userRepository.findById(me.getId()).orElseThrow();
String verifiedHash = u.getPassword();
if (!passwordEncoder.matches(req.getCurrentPassword(), verifiedHash)) throw new AppException(ErrorCode.WRONG_PASSWORD);
PasswordPolicy.validateNew(req.getNewPassword());                       // WEAK_PASSWORD (gồm giới hạn 72 byte)
// CÓ ĐIỀU KIỆN theo hash vừa xác thực: hai request đổi mật khẩu song song không thể cùng "thành công"
// rồi request sau ghi đè âm thầm request trước – request thua nhận WRONG_PASSWORD (mật khẩu hiện tại đã khác).
if (userRepository.replacePasswordIfUnchanged(u.getId(), verifiedHash, passwordEncoder.encode(req.getNewPassword())) == 0)
    throw new AppException(ErrorCode.WRONG_PASSWORD);
userRepository.bumpTokenVersion(u.getId());                             // cùng giao dịch: đổi mật khẩu ⇒ thu hồi mọi phiên cũ
User fresh = userRepository.findById(u.getId()).orElseThrow();         // hash + tokenVersion mới
return Map.of("token", jwtUtil.generateToken(new CustomUserDetails(fresh)));   // app giữ phiên hiện tại
```

Không dùng `updatePassword` (không điều kiện) hay `save()` ở đây.

### 3.3 Đăng nhập: chống dò email + tài khoản admin mặc định

Sửa `AuthService.login`:
- **Xác thực mật khẩu trước, kiểm tra khóa sau.** Hiện tại code tìm email rồi báo `ACCOUNT_LOCKED` trước khi kiểm tra mật khẩu, nên kẻ tấn công biết được email nào tồn tại.
- Chuẩn hóa email `trim().toLowerCase()` ở cả đăng ký và đăng nhập. MySQL đang dùng collation không phân biệt hoa/thường nên email cũ vẫn khớp.

`DataSeeder`: **giữ nguyên chính sách đã hoàn thiện ở Phase 0** – không sinh mật khẩu ngẫu nhiên, **không bao giờ ghi mật khẩu ra log** (chỉ log "đã tạo tài khoản ADMIN <email>"). Prod bắt buộc `ADMIN_INITIAL_PASSWORD` tường minh cho DB mới; admin còn dùng `admin123` thì xoay bằng `ADMIN_RESET_PASSWORD` hoặc đổi qua API 3.2f.

### 3.4 Giới hạn số lần đăng nhập sai (không cần thư viện ngoài)

```java
@Component
public class LoginAttemptService {
    private static final int MAX_PER_ACCOUNT_IP = 5;   // 5 lần sai / email+IP / 15 phút
    private static final int MAX_PER_IP = 30;          // 30 lần sai / IP / 15 phút
    private static final Duration WINDOW = Duration.ofMinutes(15);

    /** Một lần thử. pending = BCrypt đang chạy; xong mà sai → pending=false nhưng vẫn được đếm. */
    private static final class Attempt { final Instant at = Instant.now(); boolean pending = true; }
    /** Suất đã đặt của MỘT request – trả về cho AuthService để tất toán đúng suất đó. */
    public record Reservation(String accountKey, String ipKey, Attempt attempt) {}

    private final Map<String, Deque<Attempt>> attempts = new HashMap<>();   // mọi truy cập đều trong synchronized

    /**
     * ĐẶT CHỖ nguyên tử một lần thử TRƯỚC khi chạy BCrypt: kiểm tra hạn mức và ghi nhận trong cùng một khóa,
     * nên N request song song cùng email+IP không thể cùng lọt qua bước kiểm tra. empty → trả 429.
     */
    public synchronized Optional<Reservation> tryAcquire(String email, String ip) {
        String a = "A:" + email + "|" + ip, i = "I:" + ip;
        if (count(a) >= MAX_PER_ACCOUNT_IP || count(i) >= MAX_PER_IP) return Optional.empty();
        Attempt t = new Attempt();
        queue(a).addLast(t);
        queue(i).addLast(t);                                    // CÙNG đối tượng ở cả hai hàng đợi
        return Optional.of(new Reservation(a, i, t));
    }

    /** Sai mật khẩu / tài khoản khóa / lỗi khác: suất được giữ lại như một lần sai. */
    public synchronized void onFailure(Reservation r) { r.attempt().pending = false; }

    /**
     * Đăng nhập đúng: hoàn lại CHÍNH suất của request này (so theo đối tượng, không pollLast – có thể là suất của
     * request khác), và xóa các lần sai ĐÃ XONG của cặp email+IP. Các lần thử khác còn đang chạy BCrypt vẫn được
     * giữ, nên một lần đăng nhập đúng xen giữa không mở thêm chỗ cho chúng.
     */
    public synchronized void onSuccess(Reservation r) {
        Deque<Attempt> ip = attempts.get(r.ipKey());
        if (ip != null) ip.removeIf(x -> x == r.attempt());
        Deque<Attempt> acc = attempts.get(r.accountKey());
        if (acc != null) acc.removeIf(x -> x == r.attempt() || !x.pending);
    }

    private Deque<Attempt> queue(String k) { return attempts.computeIfAbsent(k, x -> new ArrayDeque<>()); }
    private int count(String k) {
        Deque<Attempt> q = attempts.get(k);
        if (q == null) return 0;
        Instant limit = Instant.now().minus(WINDOW);
        while (!q.isEmpty() && q.peekFirst().at.isBefore(limit)) q.pollFirst();
        return q.size();
    }

    /** Cùng khóa với tryAcquire/onSuccess/onFailure: không thể xóa một hàng đợi vừa được đặt chỗ vào. */
    @Scheduled(fixedRate = 600_000)
    public synchronized void cleanup() { attempts.keySet().removeIf(k -> count(k) == 0); }
}
```

Thêm `@EnableScheduling` vào `EventQrApplication`. Khóa theo **cặp email+IP** (không khóa theo email đơn thuần) để kẻ xấu không thể cố tình khóa tài khoản người khác.

`AuthService.login` hoàn chỉnh:

```java
public AuthResponse login(LoginRequest req) {
    String email = req.getEmail().trim().toLowerCase();
    String ip = currentIp();
    LoginAttemptService.Reservation slot = attempts.tryAcquire(email, ip).orElse(null);   // đặt chỗ TRƯỚC BCrypt
    if (slot == null) {
        audit.failure(AuditAction.LOGIN_RATE_LIMITED, null, email, "USER", null, "TOO_MANY_ATTEMPTS", null);
        throw new AppException(ErrorCode.TOO_MANY_ATTEMPTS);
    }
    boolean succeeded = false;
    try {
        Authentication auth = authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(email, req.getPassword()));
        CustomUserDetails principal = (CustomUserDetails) auth.getPrincipal();
        User user = principal.getUser();
        if (Boolean.FALSE.equals(user.getIsActive())) {
            audit.failure(AuditAction.LOGIN_LOCKED, user, null, "USER", user.getId(), "ACCOUNT_LOCKED", null);
            throw new AppException(ErrorCode.ACCOUNT_LOCKED);
        }
        attempts.onSuccess(slot);
        succeeded = true;
        audit.success(AuditAction.LOGIN_SUCCESS, user, "USER", user.getId(), null);
        return AuthResponse.builder().token(jwtUtil.generateToken(principal)).role(user.getRole())   // JwtUtil nhận CustomUserDetails
                .userId(user.getId()).name(user.getName()).email(user.getEmail()).build();
    } catch (AuthenticationException e) {
        audit.failure(AuditAction.LOGIN_FAILED, null, email, "USER", null, "INVALID_CREDENTIALS", null);
        throw new AppException(ErrorCode.INVALID_CREDENTIALS);
    } finally {
        if (!succeeded) attempts.onFailure(slot);           // mọi đường không thành công đều tính là một lần sai
    }
}
```

> Bộ đếm lưu trong RAM, phù hợp khi chạy 1 instance. Nếu chạy nhiều instance thì chuyển sang Redis hoặc Bucket4j.

### 3.5 Flutter

- Thêm `AuthRepository.logout()`: gọi `POST /api/auth/logout` (bỏ qua lỗi), sau đó `tokenStorage.clear()`, `PaintingBinding.instance.imageCache.clear()`, `setRole(AuthRole.guest)`.
- Thay 3 chỗ đăng xuất (`admin_home_screen.dart`, `organizer_home_screen.dart`, `profile_screen.dart`) bằng lời gọi hàm này.
- Cập nhật validator mật khẩu ở form đăng ký và form tạo user của admin.

**Kiểm tra Phase 3:** R1–R14 và thêm các ca sau.
- Sửa 1 ký tự trong token → 401.
- Đăng xuất xong dùng lại token cũ → 401.
- Admin khóa user đang đăng nhập → request kế tiếp của user đó trả 401.
- Sai mật khẩu 6 lần → 429.
- `POST /api/auth/logout` không token hoặc token hết hạn → **401** (không phải 500).
- 10 request sai mật khẩu **song song** cùng email+IP → đúng 5 lần kiểm tra BCrypt, 5 request còn lại 429 (test đồng thời bằng `ExecutorService` + `CountDownLatch`).
- Unit test `LoginAttemptService`: 4 suất đang chạy + 1 đăng nhập đúng xen giữa → `tryAcquire` thứ 6 vẫn bị từ chối cho tới khi các suất kia tất toán; `onSuccess` chỉ gỡ đúng suất của nó khỏi hàng đợi IP.
- Trong DB, hash của user vừa đăng nhập bắt đầu bằng `$2a$12$`.

---

## Phase 4 – RBAC, Spring Security, chống IDOR

### 4.1 Mô hình phân công: organizer chỉ thao tác sự kiện được giao

**Entity `EventStaff`** (bảng riêng, tránh `@ManyToMany` gây lỗi lazy/`hashCode` với Lombok `@Data`):

```java
@Entity
@Table(name = "event_staff",
       uniqueConstraints = @UniqueConstraint(name = "uq_event_staff", columnNames = {"event_id", "user_id"}))
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class EventStaff {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "event_id") private Event event;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "user_id") private User user;
}
```

```java
public interface EventStaffRepository extends JpaRepository<EventStaff, Long> {
    boolean existsByEventIdAndUserId(Long eventId, Long userId);

    @Query("select s.event from EventStaff s where s.user.id = :userId order by s.event.startTime desc")
    List<Event> findEventsOfStaff(@Param("userId") Long userId);

    @Query("select s.user.id from EventStaff s where s.event.id = :eventId")
    List<Long> findStaffIds(@Param("eventId") Long eventId);

    @Modifying @Query("delete from EventStaff s where s.event.id = :eventId")
    void deleteByEventId(@Param("eventId") Long eventId);
}
```

**Một điểm kiểm tra quyền duy nhất**, dùng lại ở mọi nơi:

```java
@Service
@RequiredArgsConstructor
public class EventAccessService {
    private final EventStaffRepository staffRepo;

    public void assertCanOperate(Long eventId, User user) {
        if (user.getRole() == Role.ADMIN) return;
        if (user.getRole() == Role.ORGANIZER && staffRepo.existsByEventIdAndUserId(eventId, user.getId())) return;
        throw new AppException(ErrorCode.NOT_EVENT_STAFF);
    }
}
```

**Áp dụng:**

| Chỗ sửa | Thay đổi |
|---|---|
| `OrganizerService.getMyEvents` | `findAll()` → `staffRepo.findEventsOfStaff(me.getId())` |
| `OrganizerService.getEventAttendees` | gọi `assertCanOperate(eventId, me)` ở dòng đầu |
| `TicketService.verifyTicket` | gọi `assertCanOperate(eventId, me)` **trước** khi tra vé, rồi tra vé **trong phạm vi sự kiện đó**: `ticketRepository.findByTicketCodeAndBooking_Event_Id(code, eventId)`; không thấy → `TICKET_NOT_FOUND` – vé của sự kiện khác và vé không tồn tại cho **cùng** một kết quả (không lộ vé có tồn tại hay không) |
| `CheckInService` (cả 2 hàm) | như trên (sẽ gom ở Phase 5) |
| `EventService.deleteEvent` | gọi `staffRepo.deleteByEventId(id)` trước khi xóa sự kiện |

**Giữ tương thích dữ liệu và luồng cũ:**
- Script migration (Phụ lục B, mục 1) **gán mọi ORGANIZER hiện có vào mọi sự kiện hiện có**, nên organizer cũ vẫn thấy và quét được như trước.
- `EventRequest` thêm field **tùy chọn** `List<Long> staffIds`:
  - Khi **tạo** sự kiện: nếu `staffIds == null` thì gán tất cả ORGANIZER đang hoạt động (giữ hành vi cũ). Nếu có thì chỉ gán những người được chọn. Mỗi id phải là user role ORGANIZER, nếu không thì trả `VALIDATION_ERROR`.
  - Khi **sửa**: `null` thì giữ nguyên; có giá trị thì thay toàn bộ danh sách.
- Thêm `GET /api/admin/events/{id}/staff` → `List<Long>` để form sửa điền sẵn.
- Flutter (`admin_home_screen.dart`, form tạo/sửa sự kiện): thêm ô chọn nhiều organizer (lấy danh sách từ `/api/admin/users` lọc role `ORGANIZER`) và gửi `staffIds`. **Tạo:** không chọn ai thì không gửi field (gán tất cả – hành vi cũ). **Sửa:** chỉ bỏ field khi admin **không đụng** tới danh sách (giữ nguyên); admin bỏ chọn hết → gửi **`staffIds: []`** (thu hồi toàn bộ) – nếu bỏ field, server hiểu là “giữ nguyên” và organizer cũ vẫn còn quyền. Test: sửa sự kiện, bỏ organizer cuối cùng → `GET /api/admin/events/{id}/staff` trả `[]` và organizer đó nhận 403 khi quét vé.

> Lưu ý hành vi mới: organizer **tạo sau** khi sự kiện đã có sẽ không tự động được gán. Admin cần gán qua form sửa sự kiện.

**Tiện tối ưu luôn (không đổi response):**
- `getEventAttendees` đang N+1 (mỗi người tham dự lại query toàn bộ check-in). Sửa thành 1 query lấy vé theo sự kiện (`@EntityGraph(attributePaths = "booking.user")` – chuỗi trần `@EntityGraph("booking.user")` là TÊN của một named graph chưa khai báo → lỗi lúc chạy) cộng 1 query lấy check-in, rồi ghép bằng `Map<ticketId, CheckIn>`.
- `getMyEvents` đếm check-in bằng `countByTicketBookingEventId` thay vì `findBy...().size()`.
- Ba đoạn map `CheckInHistoryResponse` lặp lại (AdminService ×2, OrganizerService) → gom vào `static CheckInHistoryResponse from(CheckIn ci)`.

### 4.2 Ảnh check-in riêng tư (đang public qua `/uploads/**`)

1. `FileStorageService.store(MultipartFile, Category)` với `enum Category { EVENT_IMAGE, CHECKIN_PHOTO }`:
   - `EVENT_IMAGE` → `./uploads/events/<uuid>.jpg` → URL `/uploads/events/<uuid>.jpg` (công khai như cũ).
   - `WebConfig` chỉ phục vụ tĩnh **`/uploads/events/**`** từ `./uploads/events/` (không còn `/uploads/**`): file sót lại ở gốc `uploads/` – kể cả ảnh check-in cũ nếu migration dừng giữa chừng – **không bao giờ** được phục vụ công khai. Ảnh sự kiện cũ (đang ở gốc `uploads/`) được chuyển vào `uploads/events/` cùng lúc ở Phụ lục B.2.
   - `CHECKIN_PHOTO` → `./private-uploads/checkins/<uuid>.jpg` (**ngoài** thư mục được phục vụ tĩnh) → URL `/api/files/checkins/<uuid>.jpg`.
2. Controller mới:
   ```java
   @GetMapping("/api/files/checkins/{filename:.+}")
   public ResponseEntity<Resource> checkinPhoto(@PathVariable String filename,
                                                @AuthenticationPrincipal CustomUserDetails me) {
       return fileAccessService.loadCheckinPhoto(filename, me.getUser());
       // service @Transactional(readOnly = true):
       //  - filename phải khớp (?i)^[0-9a-f-]{36}\.(jpg|jpeg|png)$, nếu không thì FILE_NOT_FOUND (chống path traversal)
       //    (không phân biệt hoa/thường + nhận .jpeg: bản cũ giữ nguyên đuôi file người dùng gửi, vd. .JPG/.jpeg)
       //  - checkInRepository.findByPhotoUrl("/api/files/checkins/" + filename) → không có thì FILE_NOT_FOUND
       //  - eventAccess.assertCanOperate(eventId của check-in đó, me)
       //  - trả Resource kèm Content-Type theo đuôi (jpg/jpeg → image/jpeg, png → image/png), Cache-Control: no-store (quyền có thể bị thu hồi bất kỳ lúc nào – không để thiết bị/proxy giữ bản sao)
   }
   ```
3. Di chuyển ảnh cũ (cả ảnh check-in lẫn ảnh sự kiện) và cập nhật URL theo **Phụ lục B, mục 2** – chạy khi backend đang dừng, **trước** khi khởi động bản Phase 4 (bản này không còn phục vụ gốc `/uploads/`). **Điều kiện trước:** mọi thiết bị ADMIN/ORGANIZER đã cài bản Flutter có `AuthNetworkImage` (bước 4). Widget này tải được cả URL cũ `/uploads/<file>` (đang công khai, header thừa vô hại) lẫn URL mới, nên chạy tốt với backend cũ; app cũ dùng `Image.network` không gửi token → màn lịch sử ảnh sẽ 401 ngay khi URL đổi. Thứ tự triển khai Phase 4: **Flutter (bước 4) → backend + migration (bước 1–3)**.
4. Flutter: tạo widget `AuthNetworkImage` gắn header `Authorization`, dùng thay `Image.network` **chỉ ở 4 chỗ hiển thị `photoUrl`**: `admin_home_screen.dart` (2 chỗ) và `organizer_history_screen.dart` (2 chỗ). Ảnh sự kiện giữ nguyên.
   ```dart
   /// Ảnh check-in là ảnh RIÊNG TƯ: mỗi lần hiển thị đều gọi lại API (server kiểm tra quyền lại – organizer bị gỡ
   /// khỏi sự kiện nhận 403). KHÔNG dùng Image.network/NetworkImage: khóa ImageCache của nó không gồm header
   /// Authorization, nên ảnh đã xem vẫn hiện lại từ cache sau khi mất quyền. Đi qua Dio của app → cùng kiểm tra
   /// origin và không theo redirect (6.3).
   class AuthNetworkImage extends ConsumerStatefulWidget {
     final String path; final double? width; final double? height; final BoxFit? fit;
     const AuthNetworkImage(this.path, {super.key, this.width, this.height, this.fit});

     @override
     ConsumerState<AuthNetworkImage> createState() => _AuthNetworkImageState();
   }

   class _AuthNetworkImageState extends ConsumerState<AuthNetworkImage> {
     late Future<Uint8List> _bytes;

     @override
     void initState() { super.initState(); _bytes = _load(); }

     @override
     void didUpdateWidget(AuthNetworkImage old) {
       super.didUpdateWidget(old);
       if (old.path != widget.path) _bytes = _load();
     }

     Future<Uint8List> _load() async {
       final res = await ref.read(dioProvider).get<List<int>>(widget.path,
           options: Options(responseType: ResponseType.bytes));
       return Uint8List.fromList(res.data!);
     }

     @override
     Widget build(BuildContext context) => FutureBuilder<Uint8List>(
           future: _bytes,
           builder: (context, snap) {
             // Khi path đổi, FutureBuilder vẫn giữ data của future CŨ trong lúc chờ → chỉ vẽ khi future HIỆN TẠI xong,
             // để không bao giờ hiện ảnh của dòng khác (hay ảnh chưa được kiểm tra quyền lại).
             if (snap.connectionState != ConnectionState.done) {
               return SizedBox(width: widget.width, height: widget.height,
                   child: const Center(child: CircularProgressIndicator(strokeWidth: 2)));
             }
             if (snap.hasError || !snap.hasData) return const Icon(Icons.broken_image);
             // MemoryImage so khóa cache theo ĐỐI TƯỢNG bytes → mỗi lần tải là một mục mới, không dùng lại ảnh cũ.
             // gaplessPlayback=false + key theo path: không giữ khung hình cũ trong lúc giải mã ảnh mới.
             return Image.memory(snap.data!, key: ValueKey(widget.path), width: widget.width, height: widget.height,
                 fit: widget.fit, gaplessPlayback: false,
                 errorBuilder: (_, __, ___) => const Icon(Icons.broken_image));
           },
         );
   }
   ```

### 4.3 `SecurityConfig`: từ chối mặc định, CORS trong chuỗi bảo mật

```java
http.csrf(AbstractHttpConfigurer::disable)            // API stateless dùng Bearer token → không cần CSRF
    .cors(Customizer.withDefaults())                   // dùng bean CorsConfigurationSource bên dưới
    .exceptionHandling(e -> e.authenticationEntryPoint(unauthorizedHandler).accessDeniedHandler(accessDeniedHandler))
    .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
    .authorizeHttpRequests(auth -> auth
        .requestMatchers("/error").permitAll()
        .requestMatchers(HttpMethod.POST, "/api/auth/login", "/api/auth/register").permitAll()
        .requestMatchers(HttpMethod.GET, "/uploads/events/**").permitAll()                // chỉ ảnh sự kiện; gốc /uploads/ không còn phục vụ
        .requestMatchers("/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html").permitAll() // prod đã tắt springdoc
        .requestMatchers(HttpMethod.POST, "/api/auth/logout").authenticated()
        .requestMatchers("/api/admin/**").hasRole("ADMIN")
        .requestMatchers(HttpMethod.GET, "/api/files/checkins/**").hasAnyRole("ORGANIZER", "ADMIN")
        .requestMatchers(HttpMethod.GET, "/api/tickets/verify").hasRole("ORGANIZER")
        .requestMatchers(HttpMethod.POST, "/api/check-ins", "/api/check-ins/with-photo").hasRole("ORGANIZER")
        .requestMatchers("/api/organizer/**").hasRole("ORGANIZER")
        .requestMatchers(HttpMethod.GET, "/api/events/*/attendees").hasAnyRole("ORGANIZER", "ADMIN")
        .requestMatchers(HttpMethod.POST, "/api/events/*/book").hasRole("USER")
        .requestMatchers(HttpMethod.POST, "/api/events").hasRole("ADMIN")
        .requestMatchers(HttpMethod.PUT, "/api/events/*").hasRole("ADMIN")
        .requestMatchers(HttpMethod.DELETE, "/api/events/*").hasRole("ADMIN")
        .requestMatchers(HttpMethod.GET, "/api/events", "/api/events/*").hasAnyRole("USER", "ORGANIZER", "ADMIN")
        .requestMatchers("/api/tickets/**", "/api/bookings/**").hasRole("USER")
        .requestMatchers("/api/users/me", "/api/users/me/**").authenticated()
        .anyRequest().denyAll());                      // endpoint chưa khai báo → từ chối
```

> Trước khi đổi sang `denyAll()`, đối chiếu danh sách endpoint bên trên với **mọi** lời gọi `_dio.get/post/put/delete` trong Flutter (đã đủ 23 lời gọi hiện có), rồi chạy R1–R14.

CORS (xóa `CorsConfig.java`, thay bằng bean):

```java
@Bean
CorsConfigurationSource corsConfigurationSource(@Value("${app.cors.allowed-origins}") List<String> origins) {
    CorsConfiguration c = new CorsConfiguration();
    c.setAllowedOriginPatterns(origins);          // ví dụ: http://localhost:[*]
    c.setAllowedMethods(List.of("GET", "POST", "PUT", "DELETE", "OPTIONS"));
    c.setAllowedHeaders(List.of("Authorization", "Content-Type"));
    c.setAllowCredentials(false);                  // JWT đi qua header, không dùng cookie
    c.setMaxAge(3600L);
    UrlBasedCorsConfigurationSource src = new UrlBasedCorsConfigurationSource();
    src.registerCorsConfiguration("/**", c);
    return src;
}
```

### 4.4 Phân quyền 2 lớp với `@PreAuthorize`

Đã có `@EnableMethodSecurity`. Gắn annotation ở cấp class/method (handler `AccessDeniedException` từ Phase 1 đảm bảo trả 403):

| Controller | Annotation |
|---|---|
| `AdminController` | `@PreAuthorize("hasRole('ADMIN')")` trên class |
| `CheckInController` | `@PreAuthorize("hasRole('ORGANIZER')")` trên class |
| `TicketController.verifyTicket` | `@PreAuthorize("hasRole('ORGANIZER')")` |
| `TicketController.getMyTickets/getTicketDetail`, `BookingController` | `@PreAuthorize("hasRole('USER')")` |
| `EventController.create/update/delete` | `@PreAuthorize("hasRole('ADMIN')")` |
| `OrganizerController.getMyEvents/getRecentCheckIns` | `@PreAuthorize("hasRole('ORGANIZER')")` |
| `OrganizerController.getEventAttendees` | `@PreAuthorize("hasAnyRole('ORGANIZER','ADMIN')")` |

### 4.5 Giảm lộ dữ liệu cá nhân (khuyến nghị)

`TicketVerifyResponse` đang trả `phone` và `dob` đầy đủ. Nên che bớt số điện thoại (`09****1234`). Chỉ trả `dob` nếu màn hình đối chiếu danh tính thực sự cần.

**Kiểm tra Phase 4:** R1–R14 và thêm các ca sau.
- Organizer A **không được gán** sự kiện X gọi `/api/events/X/attendees` → 403 `NOT_EVENT_STAFF`.
- Organizer A quét vé của sự kiện X → 403.
- Gọi URL ảnh check-in không kèm token → 401. Organizer không được gán → 403.
- Gọi endpoint không tồn tại → 403.

---

## Phase 5 – QR duy nhất, trạng thái vé, chống Replay & Double check-in

### 5.1 Mã vé ngẫu nhiên đủ mạnh (60 bit), có thử lại khi trùng

```java
@Component
public class TicketCodeGenerator {
    private static final char[] ALPHABET = "0123456789ABCDEFGHJKMNPQRSTVWXYZ".toCharArray(); // Crockford Base32
    private final SecureRandom random = new SecureRandom();

    /** Ví dụ: EVT-2026-K7QM-4XRT-9BZD (12 ký tự ngẫu nhiên = 60 bit) */
    public String newTicketCode() {
        StringBuilder sb = new StringBuilder("EVT-").append(Year.now().getValue()).append('-');
        for (int i = 0; i < 12; i++) {
            if (i > 0 && i % 4 == 0) sb.append('-');
            sb.append(ALPHABET[random.nextInt(ALPHABET.length)]);
        }
        return sb.toString();
    }

    /** Bí mật riêng của từng vé để ký QR động (32 byte) */
    public String newQrSecret() {
        byte[] b = new byte[32];
        random.nextBytes(b);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(b);
    }
}
```

`TicketRepository` thêm `boolean existsByTicketCode(String code)`. `BookingService`:

```java
private String uniqueCode() {
    for (int i = 0; i < 5; i++) {
        String c = codeGen.newTicketCode();
        if (!ticketRepository.existsByTicketCode(c)) return c;
    }
    throw new AppException(ErrorCode.INTERNAL_ERROR);
}
```

Ràng buộc `UNIQUE(ticket_code)` trong DB vẫn là chốt chặn cuối cùng.

### 5.2 QR động ký HMAC: chống chụp màn hình dùng lại

**Thiết kế:**
- Mỗi vé có `qrSecret` riêng. Chỉ **chủ vé** nhận được secret này (qua `TicketResponse`). Organizer và admin không bao giờ thấy.
- App sinh nội dung QR theo cửa sổ 30 giây: `EQR1.<ticketCode>.<window>.<sig>`, trong đó `window = floor(epochSeconds / 30)` và `sig = base64url(HMAC-SHA256(qrSecret, ticketCode + "." + window))[0..16 byte]`.
- Server kiểm tra chữ ký (so sánh constant-time) và độ tươi của `window`. Ảnh chụp QR sẽ hết hạn sau khoảng 3 phút.
- Chọn thiết kế **tự sinh trên máy (giống TOTP)** thay vì gọi server lấy QR mới, để khách vẫn hiển thị được QR khi mạng ở cổng sự kiện yếu.
- Mỗi vé vẫn chỉ check-in **một lần** (5.4). QR động chỉ chặn việc dùng lại ảnh chụp **trước** khi chủ vé đến cổng.

**Backend:**

`Ticket` thêm cột:

```java
@Column(name = "qr_secret", length = 64)
private String qrSecret;            // null với vé cũ cho tới khi chạy migration 5.6
```

`TicketResponse` thêm `private String qrSecret;` và `.qrSecret(ticket.getQrSecret())`. Field này chỉ dùng ở các endpoint của chủ vé (`/tickets/me`, `/tickets/{id}`, `/bookings/me`, `book`), và các endpoint này đều đã kiểm tra chủ sở hữu.

```java
@Service
public class QrTokenService {
    public static final String PREFIX = "EQR1.";
    /** Hằng số GIAO THỨC – phải trùng `kQrStepSeconds` bên Flutter; KHÔNG cấu hình được (lệch nhau → QR_EXPIRED). */
    public static final long STEP_SECONDS = 30;
    private final long step = STEP_SECONDS;
    @Value("${app.qr.max-past-steps:6}") private long maxPast;      // ~3 phút: đủ thời gian xem thông tin + chụp ảnh
    @Value("${app.qr.max-future-steps:2}") private long maxFuture;  // bù lệch đồng hồ điện thoại
    @Value("${app.checkin.allow-manual-code:true}") private boolean allowManual;

    public record Parsed(String ticketCode, boolean manual, String raw) {}

    public Parsed parse(String raw) {
        String v = raw == null ? "" : raw.trim();
        if (v.startsWith(PREFIX)) {
            String[] p = v.split("\\.");
            if (p.length != 4) throw new AppException(ErrorCode.QR_INVALID);
            return new Parsed(p[1], false, v);
        }
        // Mã nhập tay hoặc QR tĩnh của app phiên bản cũ
        if (!allowManual) throw new AppException(ErrorCode.QR_INVALID);
        return new Parsed(v.toUpperCase(), true, v);
    }

    public void verify(Parsed parsed, Ticket ticket) {
        if (parsed.manual()) {
            // Mã tĩnh chỉ là đường tương thích cho vé CŨ chưa có qr_secret. Vé đã nâng cấp phải quét QR động:
            // mã tĩnh nằm sẵn trong QR động, nếu chấp nhận nó thì QR hết hạn/ảnh chụp màn hình vẫn dùng được.
            if (ticket.getQrSecret() != null) throw new AppException(ErrorCode.QR_INVALID);
            return;
        }
        String[] p = parsed.raw().split("\\.");
        long window;
        try { window = Long.parseLong(p[2]); } catch (NumberFormatException e) { throw new AppException(ErrorCode.QR_INVALID); }
        if (ticket.getQrSecret() == null) throw new AppException(ErrorCode.QR_INVALID);
        String expected = sign(ticket.getQrSecret(), ticket.getTicketCode(), window);
        if (!MessageDigest.isEqual(expected.getBytes(StandardCharsets.US_ASCII), p[3].getBytes(StandardCharsets.US_ASCII)))
            throw new AppException(ErrorCode.QR_INVALID);
        long now = Instant.now().getEpochSecond() / step;
        if (window < now - maxPast || window > now + maxFuture) throw new AppException(ErrorCode.QR_EXPIRED);
    }

    static String sign(String secretB64, String code, long window) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(Base64.getUrlDecoder().decode(secretB64), "HmacSHA256"));
            byte[] full = mac.doFinal((code + "." + window).getBytes(StandardCharsets.UTF_8));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(Arrays.copyOf(full, 16));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }
}
```

**Flutter (phía khán giả):**

`pubspec.yaml` thêm `crypto: ^3.0.3` (gói này đã có sẵn dạng transitive). `TicketResponse` (Dart) thêm `final String? qrSecret;` → `qrSecret: json['qrSecret']`.

```dart
// lib/features/tickets/domain/qr_payload.dart
import 'dart:convert';
import 'package:crypto/crypto.dart';

/// Hằng số GIAO THỨC – phải trùng QrTokenService.STEP_SECONDS ở backend (không cấu hình riêng một phía).
const int kQrStepSeconds = 30;

String buildQrPayload(String ticketCode, String qrSecret, int epochSeconds) {
  final window = epochSeconds ~/ kQrStepSeconds;
  final key = base64Url.decode(base64Url.normalize(qrSecret));
  final mac = Hmac(sha256, key).convert(utf8.encode('$ticketCode.$window')).bytes;
  final sig = base64Url.encode(mac.sublist(0, 16)).replaceAll('=', '');
  return 'EQR1.$ticketCode.$window.$sig';
}
```

```dart
// Widget QR tự làm mới, thay QrImageView trong my_tickets_screen.dart
class DynamicTicketQr extends StatefulWidget {
  final TicketResponse ticket;
  const DynamicTicketQr({super.key, required this.ticket});
  @override State<DynamicTicketQr> createState() => _DynamicTicketQrState();
}

class _DynamicTicketQrState extends State<DynamicTicketQr> {
  Timer? _timer;
  @override
  void initState() {
    super.initState();
    _timer = Timer.periodic(const Duration(seconds: 1), (_) => setState(() {}));
  }
  @override
  void dispose() { _timer?.cancel(); super.dispose(); }

  @override
  Widget build(BuildContext context) {
    final t = widget.ticket;
    final now = DateTime.now().toUtc().millisecondsSinceEpoch ~/ 1000;
    final data = t.qrSecret == null ? t.ticketCode : buildQrPayload(t.ticketCode, t.qrSecret!, now);
    return Column(children: [
      QrImageView(data: data, size: 220),
      if (t.qrSecret != null) Text('Mã tự làm mới sau ${kQrStepSeconds - now % kQrStepSeconds}s'),
    ]);
  }
}
```

**Flutter (phía organizer):**
- `qr_scanner_screen.dart` **không cần sửa**, vì vẫn gửi nguyên chuỗi quét được làm `ticketCode`.
- `organizer_repository.dart`: đổi chuỗi query nối tay sang `queryParameters: {'code': code, 'eventId': eventId}` (và tương tự với `with-photo`) để mã hóa URL đúng chuẩn.
- `checkin_preview_screen.dart`: khi chuyển sang màn kết quả, dùng `_ticketInfo?['ticketCode'] ?? widget.ticketCode` để hiển thị mã vé gọn thay vì cả chuỗi QR.

### 5.3 Gom kiểm tra trạng thái vé vào **một** chỗ

Hiện có 3 bản sao logic trong `verifyTicket`, `checkIn` và `checkInWithPhoto`. Gom lại:

```java
@Service
@RequiredArgsConstructor
public class TicketGate {
    private final TicketRepository ticketRepository;
    private final QrTokenService qr;
    private final EventAccessService access;
    @Value("${app.checkin.open-before-hours:4}") private long openBeforeHours;
    @Value("${app.checkin.close-after-hours:0}") private long closeAfterHours;

    public record Admitted(Ticket ticket, boolean manual) {}

    public Admitted inspect(String raw, Long eventId, User operator) {
        access.assertCanOperate(eventId, operator);                       // IDOR
        QrTokenService.Parsed p = qr.parse(raw);
        // Chỉ tra TRONG sự kiện đã được phép: vé sự kiện khác ≡ vé không tồn tại (không lộ thông tin vé)
        Ticket t = ticketRepository.findByTicketCodeAndBooking_Event_Id(p.ticketCode(), eventId)
                .orElseThrow(() -> new AppException(ErrorCode.TICKET_NOT_FOUND));
        // Hủy vé xoay qr_secret → QR động hiển thị TRƯỚC khi hủy không còn khớp chữ ký. Kiểm tra hủy TRƯỚC chữ ký
        // để cả QR động lẫn mã nhập tay đều nhận TICKET_CANCELLED (người quét đã có quyền với sự kiện này).
        if (t.getBooking().getStatus() != BookingStatus.CONFIRMED) throw new AppException(ErrorCode.TICKET_CANCELLED);
        qr.verify(p, t);                                                  // chữ ký + hạn QR (Replay)
        Event e = t.getBooking().getEvent();
        LocalDateTime now = LocalDateTime.now();
        if (now.isBefore(e.getStartTime().minusHours(openBeforeHours))) throw new AppException(ErrorCode.CHECKIN_TOO_EARLY);
        if (now.isAfter(e.getEndTime().plusHours(closeAfterHours))) throw new AppException(ErrorCode.CHECKIN_CLOSED);
        if (t.getStatus() != TicketStatus.VALID) throw new AppException(ErrorCode.TICKET_ALREADY_CHECKED_IN);
        return new Admitted(t, p.manual());
    }
}
```

- `TicketService.verifyTicket(code, eventId, me)` → `gate.inspect(...)` rồi map sang `TicketVerifyResponse` như cũ. Bắt `AppException` để audit `TICKET_VERIFY_FAILED`.
- `CheckInService`: gộp 2 hàm thành `doCheckIn(raw, eventId, photoOrNull, me)`. Hai endpoint cũ vẫn giữ nguyên và chỉ gọi `doCheckIn`.

> `CHECKIN_CLOSED` là quy tắc mới: sau giờ kết thúc sự kiện thì không check-in được nữa. Nếu đang demo với sự kiện đã qua, tăng `app.checkin.close-after-hours`.

### 5.4 Double check-in: giữ 3 lớp hiện có, dọn file ảnh khi thất bại

Giữ nguyên ba lớp đang hoạt động tốt: kiểm tra `status == VALID`, `@Version` (optimistic lock) và `UNIQUE(ticket_id)` ở `check_ins`. Bổ sung:

```java
String photoUrl = photo != null ? storage.store(photo, Category.CHECKIN_PHOTO) : null;
try {
    ticket.setStatus(TicketStatus.CHECKED_IN);
    CheckIn ci = checkInRepository.save(CheckIn.builder().ticket(ticket).checkedInBy(me).photoUrl(photoUrl).build());
    ticketRepository.saveAndFlush(ticket);         // kích hoạt kiểm tra @Version ngay lập tức
    audit.success(AuditAction.CHECKIN_SUCCESS, me, "TICKET", ticket.getId(), "manual=" + admitted.manual());
    return ...;
} catch (ObjectOptimisticLockingFailureException | DataIntegrityViolationException ex) {
    // Check-in song song, HOẶC vé vừa bị hủy (hủy tăng @Version – mục 5.5): quét lại sẽ ra đúng lý do (TICKET_CANCELLED…)
    storage.deleteQuietly(photoUrl);               // không để lại ảnh mồ côi
    audit.failure(AuditAction.CHECKIN_FAILED, me, null, "TICKET", ticket.getId(), "TICKET_ALREADY_CHECKED_IN", "race");
    throw new AppException(ErrorCode.TICKET_ALREADY_CHECKED_IN);
}
```

### 5.5 Hủy vé mềm (soft-cancel), giữ lịch sử phục vụ truy vết

Hiện tại hủy vé là **xóa cứng** ticket và booking, nên mất dấu vết. Chuyển sang soft-cancel nhưng **không cần đổi schema**, vì `BookingStatus.CANCELLED` đã có sẵn trong cả DB lẫn code, và `TicketResponse` đã tự trả `"CANCELLED"` khi booking bị hủy.

> Không dùng `TicketStatus.CANCELLED`: cột `tickets.status` trong DB là `ENUM('VALID','CHECKED_IN')`. Muốn dùng giá trị này thì phải `ALTER TABLE` trước.

`BookingService.cancelTicket`:

```java
if (!booking.getUser().getId().equals(me.getId())) throw new AppException(ErrorCode.FORBIDDEN);
if (booking.getStatus() == BookingStatus.CANCELLED) return;
// Khóa hàng ticket + tăng @Version cho MỌI vé (kể cả vé chưa có qr_secret – lúc đó không có gì khác ghi vào ticket):
//  - check-in đã commit trước → refresh đọc thấy CHECKED_IN → từ chối hủy;
//  - check-in đang chạy (đã đọc version cũ) → saveAndFlush của nó lỗi optimistic lock (mục 5.4) → không check-in được.
// Nếu không có bước này, hủy chỉ ghi Booking còn check-in ghi Ticket: cả hai cùng commit, khách vào cửa mà ghế bị trả lại.
entityManager.refresh(ticket, LockModeType.PESSIMISTIC_FORCE_INCREMENT);
if (ticket.getStatus() == TicketStatus.CHECKED_IN) throw new AppException(ErrorCode.TICKET_CANNOT_CANCEL); // trước đây gây lỗi FK → 500
// (giữ nguyên kiểm tra hạn hủy)
booking.setStatus(BookingStatus.CANCELLED);
if (ticket.getQrSecret() != null) ticket.setQrSecret(codeGen.newQrSecret());   // vô hiệu hóa QR động đang hiển thị
audit.success(AuditAction.BOOKING_CANCELLED, me, "TICKET", ticket.getId(), null);
```

`BookingService.book`: đặt lại sau khi hủy thì **tái kích hoạt** booking cũ, vì DB có `UNIQUE(user_id, event_id)`:

```java
// BookingService: @Value("${app.qr.issue-secrets:false}") private boolean issueSecrets;
Optional<Booking> existing = bookingRepository.findByUserIdAndEventId(userId, eventId);
if (existing.isPresent() && existing.get().getStatus() == BookingStatus.CONFIRMED)
    throw new AppException(ErrorCode.ALREADY_REGISTERED);
// ... (giữ nguyên các kiểm tra: OPEN, chưa hết hạn, còn chỗ) ...
final Booking booking = existing.orElseGet(() -> Booking.builder().user(userRepository.getReferenceById(userId)).event(event).build());
booking.setStatus(BookingStatus.CONFIRMED);
bookingRepository.save(booking);
Ticket ticket = ticketRepository.findByBookingId(booking.getId())
        .orElseGet(() -> Ticket.builder().booking(booking).version(0L).build());
ticket.setTicketCode(uniqueCode());                // cấp mã mới, mã cũ vô hiệu
// Chỉ cấp secret khi app.qr.issue-secrets=true (sau khi app QR động đã phát hành): app cũ chỉ hiển thị ticketCode,
// mà vé có secret thì từ chối mã tĩnh → khách dùng app cũ sẽ không check-in được.
ticket.setQrSecret(issueSecrets ? codeGen.newQrSecret() : null);
ticket.setStatus(TicketStatus.VALID);
ticketRepository.save(ticket);
```

Các chỗ phải sửa theo để **không đổi giao diện**:

| Chỗ | Sửa |
|---|---|
| `TicketService.getMyTickets` | chỉ lấy vé có booking `CONFIRMED` (`findByBookingUserIdAndBookingStatus`), nên vé đã hủy vẫn “biến mất” như trước |
| `BookingService.getMyBookings` | dùng luôn query trên, bỏ vòng lặp O(n²) |
| `EventService.deleteEvent` | **không xóa lịch sử đặt vé**: đổi điều kiện chặn từ “có booking `CONFIRMED`” sang “có **bất kỳ** booking nào” (`bookingRepository.existsByEventId(id)`, kể cả `CANCELLED`) → vẫn trả **409 `EVENT_HAS_BOOKINGS`** như cũ; muốn ẩn sự kiện thì admin đặt `status = CLOSED` (đóng/lưu trữ) thay vì xóa. Chỉ sự kiện **chưa từng có booking** mới xóa được (xóa `event_staff` trước). Không thêm lệnh `delete` hàng loạt nào cho `Booking`/`Ticket` |
| Đếm chỗ / danh sách người tham dự | đã lọc `CONFIRMED`, không cần sửa |

### 5.6 Migration vé cũ (chạy một lần)

```java
@Component
@ConditionalOnProperty(name = "app.migration.harden-tickets", havingValue = "true")
@RequiredArgsConstructor
@Slf4j
public class TicketHardeningMigration implements CommandLineRunner {
    private final TicketRepository ticketRepository;
    private final TicketCodeGenerator gen;
    @Value("${app.qr.issue-secrets:false}") private boolean issueSecrets;

    @Override
    @Transactional
    public void run(String... args) {
        if (!issueSecrets) {   // cấp secret cho vé cũ = bắt buộc QR động → chỉ khi app mới đã tới tay người dùng
            throw new IllegalStateException("Bật app.qr.issue-secrets=true (sau khi phát hành app QR động) trước khi chạy migration.");
        }
        int n = 0;
        for (Ticket t : ticketRepository.findAll()) {
            boolean changed = false;
            if (t.getQrSecret() == null) { t.setQrSecret(gen.newQrSecret()); changed = true; }
            if (t.getStatus() == TicketStatus.VALID && t.getTicketCode().matches("EVT-\\d{4}-[0-9A-F]{5}")) {
                String c;
                do { c = gen.newTicketCode(); } while (ticketRepository.existsByTicketCode(c));
                t.setTicketCode(c);
                changed = true;
            }
            if (changed) n++;
        }
        log.info("TicketHardeningMigration: cập nhật {} vé", n);
    }
}
```

**Thứ tự triển khai Phase 5** (để app cũ không bị chặn): (1) backend Phase 5 với `app.qr.issue-secrets=false` – vé mới vẫn là mã tĩnh, app cũ check-in như trước; (2) phát hành Flutter mới (hiển thị QR động khi vé có `qrSecret`, mã tĩnh khi không); (3) khi người dùng đã cập nhật app, đặt `app.qr.issue-secrets=true` (vé mới có QR động) rồi chạy migration dưới đây cho vé cũ. Người còn dùng app cũ sau bước 3 phải cập nhật app mới check-in được – đó là mục đích của việc siết.

Chạy một lần với `--app.migration.harden-tickets=true` (cùng `app.qr.issue-secrets=true`), sau đó tắt. App luôn lấy vé từ server, nên người dùng sẽ tự thấy QR mới. Ảnh chụp QR cũ sẽ mất hiệu lực, đây là hành vi mong muốn.

### 5.7 Siết chặt sau khi mọi người đã cập nhật app

Khi tất cả thiết bị đã dùng app có QR động, cân nhắc đặt `app.checkin.allow-manual-code=false` (chặn hẳn đường QR tĩnh/nhập tay). Sau mục 5.6 mọi vé đều có `qr_secret`, nên nhập tay đã tự hết tác dụng: mã tĩnh **không bao giờ** thay được QR động của vé đã nâng cấp. Khách hết pin → đăng nhập tài khoản của mình trên một điện thoại khác để mở QR động (vé luôn lấy từ server). Mọi lần nhập tay với vé cũ đều được ghi `CHECKIN_SUCCESS manual=true` để hậu kiểm.

**Kiểm tra Phase 5:** R1–R14 và thêm các ca sau.
- Chụp màn hình QR, đợi hơn 4 phút rồi quét → `QR_EXPIRED`.
- Nhập tay mã vé (phần `ticketCode` trong QR động) của vé đã có `qr_secret` → `QR_INVALID`.
- Test đồng thời (vé **chưa** có `qr_secret` và vé có): một luồng hủy vé, một luồng check-in cùng lúc (`CountDownLatch`), lặp 50 lần → không bao giờ có vé vừa `CHECKED_IN` vừa thuộc booking `CANCELLED`; đúng một thao tác thành công.
- Sửa 1 ký tự trong chuỗi QR → `QR_INVALID`.
- Hai máy quét cùng lúc 1 vé → đúng 1 máy thành công.
- Hủy vé rồi quét → `TICKET_CANCELLED`.
- Hủy rồi đặt lại → vé mới với mã mới.
- Vé đã check-in thì không hủy được.

---

## Phase 6 – Flutter Secure Storage & Android Keystore

### 6.1 `TokenStorage`: cấu hình tường minh

```dart
class TokenStorage {
  static const _key = 'jwt_token';
  static const _roleKey = 'user_role';

  static const _storage = FlutterSecureStorage(
    // Android: flutter_secure_storage 10.x mặc định mã hóa bằng khóa nằm trong Android Keystore.
    // Trước khi thêm tham số cho AndroidOptions, đối chiếu README đúng phiên bản trong pubspec.lock.
    aOptions: AndroidOptions(),
    iOptions: IOSOptions(accessibility: KeychainAccessibility.first_unlock_this_device),
  );
  // ... giữ nguyên save/read/saveRole/readRole/clear
}
```

`event_ticket_app/android/app/build.gradle.kts`: Keystore AES đầy đủ từ API 23 trở lên, nên đặt:

```kotlin
minSdk = maxOf(flutter.minSdkVersion, 23)
```

### 6.2 Chặn sao lưu dữ liệu ứng dụng

`AndroidManifest.xml` (thẻ `<application>`):

```xml
android:allowBackup="false"
android:fullBackupContent="false"
android:dataExtractionRules="@xml/data_extraction_rules"
```

`android/app/src/main/res/xml/data_extraction_rules.xml` (Android 12+):

```xml
<?xml version="1.0" encoding="utf-8"?>
<data-extraction-rules>
    <cloud-backup><exclude domain="sharedpref" path="."/></cloud-backup>
    <device-transfer><exclude domain="sharedpref" path="."/></device-transfer>
</data-extraction-rules>
```

### 6.3 Chỉ gắn token khi gọi đúng server

Trong `api_client.dart`: **tắt tự theo redirect** – interceptor chỉ chạy cho URL ban đầu, còn `HttpClient` của Dart khi tự theo redirect sẽ chuyển tiếp cả header `Authorization` (kể cả sang cùng host khác cổng) mà không qua kiểm tra origin. API của app không dùng redirect, nên 3xx được coi là lỗi:

```dart
final dio = Dio(BaseOptions(
  baseUrl: AppConfig.baseUrl,
  followRedirects: false,                              // không bao giờ mang token theo redirect
  maxRedirects: 0,
  validateStatus: (s) => s != null && s >= 200 && s < 300,
  // ... connectTimeout / receiveTimeout / headers như cũ
));
```

Interceptor:

```dart
onRequest: (options, handler) async {
  final api = Uri.parse(AppConfig.baseUrl);
  final u = options.uri;
  // Cùng ORIGIN: scheme + host + cổng (Uri.port trả cổng mặc định 80/443 khi URL không ghi cổng).
  // Chỉ so host thì http://<host>:<cổng khác> hay http:// thay cho https:// vẫn nhận được token.
  final sameOrigin = u.scheme == api.scheme && u.host == api.host && u.port == api.port;
  final token = await storage.read();
  if (token != null && sameOrigin) {
    options.headers['Authorization'] = 'Bearer $token';
  }
  handler.next(options);
},
```

Test: server giả trả `302 Location: http://<cùng host>:<cổng khác>/` → request lỗi, server ở cổng kia **không** nhận được header `Authorization`.

### 6.4 Vòng đời token

- Đăng xuất: dùng `AuthRepository.logout()` (Phase 3.5). Hàm này thu hồi token phía server rồi mới xóa trên máy.
- Hiện app luôn mở ở `/login` nhưng token cũ vẫn nằm trong storage mà không ai dùng. Chọn **một** trong hai cách:
  - (a) Khôi phục phiên: trong `main()` đọc token → gọi `GET /api/users/me` → lấy `role` **từ server** để `setRole`. Nếu 401 thì `clear()`.
  - (b) Gọi `clear()` ngay khi khởi động.
- Role lưu trong storage **chỉ dùng để điều hướng giao diện**. Mọi quyền thật do server kiểm tra (Phase 4).

### 6.5 Bản release

- Tạo keystore ký release riêng (`key.properties` + `.jks` đã được ignore ở Phase 0), thay `signingConfig = signingConfigs.getByName("debug")`.
- **Chưa build bản phát hành ở Phase 6:** `AppConfig` hiện cố định `http://10.0.2.2:8080` và chỉ đọc `API_BASE_URL` từ mục 7.4, còn bản release Android chặn `http://`. Lệnh build phát hành (kèm `--obfuscate --split-debug-info`) và bước kiểm tra kết nối trên máy thật nằm ở **cuối mục 7.4**. Ở Phase 6 chỉ cần keystore + `signingConfig` sẵn sàng.
- (Tùy chọn) đổi `applicationId` khỏi `com.example...`.

**Kiểm tra Phase 6:**
- `adb shell run-as <applicationId> cat shared_prefs/FlutterSecureStorage.xml` → chỉ thấy dữ liệu đã mã hóa, không thấy JWT dạng rõ.
- `adb backup` không lấy được dữ liệu.
- Đăng xuất → đăng nhập lại bình thường.

---

## Phase 7 – HTTPS/TLS toàn tuyến

### 7.1 Tạo chứng chỉ cho môi trường dev bằng mkcert

```powershell
winget install FiloSottile.mkcert        # hoặc: choco install mkcert
mkcert -install
cd backend; New-Item -ItemType Directory -Force certs | Out-Null
mkcert -pkcs12 -p12-file certs/eventqr-dev.p12 localhost 127.0.0.1 10.0.2.2 <IP-LAN-may-ban>
mkcert -CAROOT                           # thư mục chứa rootCA.pem
```

- File `.p12` có mật khẩu mặc định là `changeit`.
- Copy **`rootCA.pem`** (chứng chỉ công khai) sang `event_ticket_app/assets/certs/dev_root_ca.pem`, và tạo bản **DER** cho iOS (trên iOS `setTrustedCertificatesBytes` chỉ nhận đúng một chứng chỉ DER): `openssl x509 -in rootCA.pem -outform der -out event_ticket_app/assets/certs/dev_root_ca.der`.
- **Tuyệt đối không copy `rootCA-key.pem`.**

### 7.2 Spring Boot chạy HTTPS

`application-https.properties`:

```properties
server.port=8443
server.ssl.enabled=true
server.ssl.key-store=file:./certs/eventqr-dev.p12
server.ssl.key-store-type=PKCS12
server.ssl.key-store-password=${SSL_KEYSTORE_PASSWORD:changeit}
server.ssl.enabled-protocols=TLSv1.3,TLSv1.2
app.cors.allowed-origins=https://localhost:[*],https://127.0.0.1:[*]
```

Chạy với `SPRING_PROFILES_ACTIVE=dev,https`. Khi bật SSL, server chỉ còn mở cổng 8443, cổng HTTP 8080 không còn. Spring Security tự thêm header HSTS cho request HTTPS.

**Production:** dùng domain thật và để reverse proxy (Caddy/Nginx) cấp chứng chỉ Let's Encrypt. Backend chỉ lắng nghe `127.0.0.1:8080`, thêm `server.forward-headers-strategy=native`. Ví dụ Caddyfile:

```
api.ten-mien-cua-ban.vn {
    reverse_proxy 127.0.0.1:8080
}
```

### 7.3 Mã hóa kết nối MySQL

`DB_URL` đổi `useSSL=false&allowPublicKeyRetrieval=true` thành `sslMode=REQUIRED`. MySQL 8 tự sinh chứng chỉ server. Trên production nên dùng `sslMode=VERIFY_CA` kèm truststore.

### 7.4 Flutter dùng HTTPS

`app_config.dart`:

```dart
class AppConfig {
  static const _envUrl = String.fromEnvironment('API_BASE_URL');

  static String get baseUrl {
    // Bản release KHÔNG được rơi về địa chỉ dev (10.0.2.2 / localhost cũng bắt đầu bằng https:// nên kiểm tra
    // HTTPS không bắt được) → bắt buộc --dart-define=API_BASE_URL.
    if (kReleaseMode && _envUrl.isEmpty) {
      throw StateError('Bản release phải build với --dart-define=API_BASE_URL=https://<domain>');
    }
    final url = _envUrl.isNotEmpty
        ? _envUrl
        : (kIsWeb ? 'https://localhost:8443' : 'https://10.0.2.2:8443');
    if (kReleaseMode && !url.startsWith('https://')) {
      throw StateError('Bản release bắt buộc dùng HTTPS');
    }
    return url;
  }
}
```

Tin CA dev cho **mọi** `HttpClient` (Dio và cả `Image.network`) bằng `HttpOverrides`. Dùng import có điều kiện để bản Web vẫn biên dịch được:

```dart
// lib/core/network/tls/tls_setup.dart
export 'tls_setup_stub.dart' if (dart.library.io) 'tls_setup_io.dart';

// lib/core/network/tls/tls_setup_stub.dart
Future<void> setupTls() async {}

// lib/core/network/tls/tls_setup_io.dart
import 'dart:io';
import 'package:flutter/foundation.dart';
import 'package:flutter/services.dart';

const _useDevCa = bool.fromEnvironment('USE_DEV_CA', defaultValue: kDebugMode);

Future<void> setupTls() async {
  if (!_useDevCa) return;                       // release dùng chứng chỉ thật → không cần
  // iOS chỉ nhận MỘT chứng chỉ DER; Android/desktop nhận PEM
  final cert = await rootBundle.load(
      Platform.isIOS ? 'assets/certs/dev_root_ca.der' : 'assets/certs/dev_root_ca.pem');
  final ctx = SecurityContext(withTrustedRoots: true)
    ..setTrustedCertificatesBytes(cert.buffer.asUint8List());
  HttpOverrides.global = _DevCaOverrides(ctx);
}

class _DevCaOverrides extends HttpOverrides {
  final SecurityContext _ctx;
  _DevCaOverrides(this._ctx);
  @override
  HttpClient createHttpClient(SecurityContext? context) => super.createHttpClient(_ctx);
}
```

`main.dart`:

```dart
Future<void> main() async {
  WidgetsFlutterBinding.ensureInitialized();
  AppConfig.baseUrl;                 // kiểm tra cấu hình ngay khi mở app (release thiếu API_BASE_URL → dừng rõ ràng)
  await setupTls();
  runApp(const ProviderScope(child: MyApp()));
}
```

`pubspec.yaml` → `flutter: assets:` gồm `- assets/certs/dev_root_ca.pem` và `- assets/certs/dev_root_ca.der`.

Chạy trên máy thật: `flutter run --dart-define=API_BASE_URL=https://<IP-LAN>:8443`.

**Build bản phát hành** (sau khi backend production đã có HTTPS – 7.2): `flutter build apk --release --dart-define=API_BASE_URL=https://api.ten-mien-cua-ban.vn --obfuscate --split-debug-info=build/symbols` (thiếu `API_BASE_URL` → app dừng ngay khi mở). Kiểm tra trước khi phát hành: cài APK lên **máy thật** (không phải emulator) → đăng nhập, mở danh sách sự kiện, xem vé thành công; `adb logcat` không có lỗi TLS/kết nối.

> (Tùy chọn, nâng cao) **Certificate pinning** cho production: dùng `SecurityContext(withTrustedRoots: false)` và chỉ nạp chứng chỉ gốc của CA bạn dùng (ví dụ ISRG Root X1 của Let's Encrypt). App sẽ chỉ tin đúng CA đó.

### 7.5 Chặn cleartext ở tầng Android

`res/xml/network_security_config.xml`:

```xml
<?xml version="1.0" encoding="utf-8"?>
<network-security-config>
    <base-config cleartextTrafficPermitted="false" />
</network-security-config>
```

Manifest: `android:networkSecurityConfig="@xml/network_security_config"` và `android:usesCleartextTraffic="false"`.

> Cấu hình này áp dụng cho các thành phần native của Android. `HttpClient` của Dart không đọc file này, nên chốt chặn ở tầng Dart là kiểm tra `kReleaseMode` trong `AppConfig` phía trên.

**Kiểm tra Phase 7:**
- `curl -v --cacert "<CAROOT>/rootCA.pem" https://localhost:8443/api/events` → 401 JSON, handshake TLS 1.3.
- `curl http://localhost:8080` → không kết nối được.
- Chạy R1–R14 trên emulator.
- (Tùy chọn) bắt gói bằng Wireshark chỉ thấy TLS.

---

## Phase 8 – Kiểm thử bảo mật & nghiệm thu 100%

### 8.1 Bảng nghiệm thu

| # | Cơ chế | Tiêu chí “đạt 100%” | Bằng chứng |
|---|---|---|---|
| 1 | BCrypt | Mọi mật khẩu được băm BCrypt cost 12; không còn mật khẩu mặc định; có policy mật khẩu | `SELECT password FROM users` → `$2a$12$...`; test đăng ký mật khẩu yếu → 400 |
| 2 | JWT | Ký HS256 với secret ≥ 256 bit lấy từ biến môi trường; có hạn dùng và issuer; thu hồi được khi logout/khóa/đổi mật khẩu; chống brute-force | Test token bị sửa, token hết hạn, token sau logout → 401; sai 6 lần → 429 |
| 3 | RBAC | 3 role; phân quyền 2 lớp (URL + `@PreAuthorize`); không tự nâng quyền được | Ma trận test role × endpoint (8.2) |
| 4 | Spring Security | Stateless; từ chối mặc định (`denyAll`); CORS giới hạn; Swagger tắt ở prod; trả 401/403 chuẩn | Gọi endpoint lạ → 403; không token → 401 |
| 5 | Chống IDOR | Mọi truy cập theo id đều kiểm tra chủ sở hữu hoặc phân công (`EventAccessService`); ảnh check-in riêng tư | Test chéo user/organizer → 403 |
| 6 | QR định danh duy nhất | Mã 60-bit SecureRandom + `UNIQUE` + thử lại khi trùng | Test sinh 100k mã không trùng; ràng buộc DB |
| 7 | Kiểm tra trạng thái vé | Kiểm tra hủy / sai sự kiện / quá sớm / đã kết thúc / đã dùng ở **một** chỗ (`TicketGate`) | Test từng mã lỗi |
| 8 | Chống Replay | QR động ký HMAC theo cửa sổ 30s, hạn khoảng 3 phút, so sánh constant-time | QR chụp màn hình cũ → `QR_EXPIRED`; QR bị sửa → `QR_INVALID` |
| 9 | Chống Double check-in | Trạng thái + `@Version` + `UNIQUE(ticket_id)` | Test 2 request song song → đúng 1 thành công |
| 10 | Flutter Secure Storage | Token/role chỉ nằm trong secure storage, xóa khi logout/401 | Kiểm tra bằng `adb` (Phase 6) |
| 11 | Android Keystore | Khóa mã hóa nằm trong Keystore (mặc định plugin 10.x, minSdk 23); chặn backup | Manifest + `adb backup` |
| 12 | HTTPS/TLS | App ↔ API dùng TLS 1.2/1.3, release bắt buộc https; API ↔ MySQL dùng SSL | curl / Wireshark |
| 13 | Kiểm tra đầu vào | Mọi DTO có ràng buộc; lỗi đầu vào → 400; upload kiểm tra magic bytes | Test fuzz cơ bản |
| 14 | Chống SQL Injection | 100% truy vấn qua JPA/JPQL có tham số, không có native query nối chuỗi; user DB quyền tối thiểu | `grep -rn "createNativeQuery\|nativeQuery = true"` → rỗng; thử `' OR 1=1 --` → 401 |
| 15 | Log đăng nhập | `LOGIN_SUCCESS/FAILED/LOCKED/RATE_LIMITED/LOGOUT` có IP, user-agent, thời gian | `audit.log` + bảng `audit_logs` |
| 16 | Log đặt vé | `BOOKING_CREATED/FAILED/CANCELLED`; hủy vé không xóa dữ liệu | như trên |
| 17 | Log check-in | `CHECKIN_SUCCESS` (manual hay không) / `CHECKIN_FAILED` / `TICKET_VERIFY_FAILED` / `ACCESS_DENIED` | như trên |

### 8.2 Ma trận phân quyền (viết thành test MockMvc)

| Endpoint | Ẩn danh | USER | ORGANIZER (được gán) | ORGANIZER (không gán) | ADMIN |
|---|---|---|---|---|---|
| `GET /api/events` | 401 | 200 | 200 | 200 | 200 |
| `POST /api/events` | 401 | 403 | 403 | 403 | 201 |
| `POST /api/events/{id}/book` | 401 | 201 | 403 | 403 | 403 |
| `GET /api/tickets/{id}` (vé người khác) | 401 | 403 | 403 | 403 | 403 |
| `GET /api/tickets/verify` | 401 | 403 | 200 | 403 | 403 |
| `POST /api/check-ins/with-photo` | 401 | 403 | 200 | 403 | 403 |
| `GET /api/events/{id}/attendees` | 401 | 403 | 200 | 403 | 200 |
| `GET /api/files/checkins/{f}` | 401 | 403 | 200 | 403 | 200 |
| `GET /api/admin/users` | 401 | 403 | 403 | 403 | 200 |
| `GET /api/admin/audit-logs` | 401 | 403 | 403 | 403 | 200 |

### 8.3 Test đồng thời cho Double check-in

```java
@Test
void onlyOneConcurrentCheckInSucceeds() throws Exception {
    // chuẩn bị: 1 vé VALID, token của organizer được gán sự kiện
    ExecutorService pool = Executors.newFixedThreadPool(2);
    CountDownLatch start = new CountDownLatch(1);
    Callable<Integer> call = () -> {
        start.await();
        return mvc.perform(post("/api/check-ins").header("Authorization", "Bearer " + orgToken)
                .contentType(APPLICATION_JSON)
                .content("{\"ticketCode\":\"" + code + "\",\"eventId\":" + eventId + "}"))
                .andReturn().getResponse().getStatus();
    };
    Future<Integer> a = pool.submit(call), b = pool.submit(call);
    start.countDown();
    assertThat(List.of(a.get(), b.get())).containsExactlyInAnyOrder(200, 409);
}
```

### 8.4 Quét tự động (tùy chọn)

- OWASP ZAP baseline scan vào `https://localhost:8443` (môi trường dev).
- `mvn org.owasp:dependency-check-maven:check` để kiểm tra lỗ hổng trong thư viện.
- `flutter pub outdated` để cập nhật các gói Flutter.

---

## Phụ lục A – Cấu hình mới

| Khóa | Mặc định | Ý nghĩa |
|---|---|---|
| `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` | – | Kết nối DB (lấy từ `secrets.properties` hoặc biến môi trường) |
| `JWT_SECRET` | – | Base64, ≥ 32 byte |
| `app.jwt.expiration-ms` | `86400000` | Thời hạn token |
| `app.admin.initial-password` | rỗng | Mật khẩu admin khi tạo lần đầu; rỗng thì sinh ngẫu nhiên |
| `app.cors.allowed-origins` | `http://localhost:[*]` | Danh sách origin cho Flutter Web |
| `app.upload.dir` | `./uploads` | Ảnh sự kiện (công khai) |
| `app.upload.private-dir` | `./private-uploads/checkins` | Ảnh check-in (cần đăng nhập + quyền) |
| `app.qr.max-past-steps` | `6` | QR còn hiệu lực trong khoảng 3 phút |
| `app.qr.max-future-steps` | `2` | Bù lệch đồng hồ điện thoại |
| `app.checkin.allow-manual-code` | `true` | Cho nhập mã tay / QR tĩnh cũ – **chỉ** với vé chưa có `qr_secret` |
| `app.qr.issue-secrets` | `false` | Cấp `qr_secret` (QR động) cho vé mới; chỉ bật sau khi app QR động đã phát hành (mục 5.6) |
| `app.checkin.open-before-hours` | `4` | Mở soát vé trước giờ bắt đầu |
| `app.checkin.close-after-hours` | `0` | Đóng soát vé sau giờ kết thúc |
| `app.migration.harden-tickets` | `false` | Bật 1 lần để cấp `qrSecret` và đổi mã vé yếu |
| `SSL_KEYSTORE_PASSWORD` | `changeit` | Mật khẩu file `.p12` |
| `LOG_DIR` | `./logs` | Thư mục `app.log`, `audit.log` |

Flutter `--dart-define`: `API_BASE_URL`, `USE_DEV_CA`.

---

## Phụ lục B – Script migration dữ liệu

**Thay đổi lược đồ ở các Phase sau (`audit_logs`, `users.token_version`, `tickets.qr_secret`, `event_staff`…):** chỉ ở **dev** (`ddl-auto=update`) Hibernate mới tự tạo. Ở **prod** (`ddl-auto=validate`, tài khoản app **không** có quyền DDL) app sẽ dừng khởi động khi entity trỏ tới bảng/cột chưa có. Vì vậy mỗi Phase thêm bảng/cột phải kèm: (1) script nâng cấp **idempotent** `backend/db/upgrade-phase<N>.sql` (kiểm tra `information_schema` như `upgrade-legacy-schema.sql`), do tài khoản quản trị chạy **trước** khi khởi động bản mới, sau khi đã sao lưu; (2) cập nhật `backend/schema.sql` cho cài mới; (3) kiểm tra: prod khởi động được trên cả DB tạo mới từ `schema.sql` lẫn DB cũ đã chạy script.

Các bước chạy tay: **dừng mọi instance backend** (giữ dừng tới khi nâng cấp + kiểm tra xong, để bản sao lưu không thiếu các ghi mới), **sao lưu DB trước**, ghi file **ra ngoài thư mục repo** (bản dump chứa dữ liệu cá nhân và hash mật khẩu, không được lọt vào git): `mysqldump --protocol=TCP -h <host> -P <port> -u <admin_user> -p --single-transaction --no-tablespaces --result-file="$BK" <db>` với `BK="$(mktemp "$HOME/eventqr-backup-<thời điểm>-XXXXXX")"` (mỗi lần một file mới, quyền chỉ chủ sở hữu đọc được, không ghi đè bản sao lưu tốt trước đó) với `<host>`, `<port>`, `<db>` lấy **đúng từ `DB_URL`** (cùng giá trị dùng cho mọi lệnh migration bên dưới) và `<admin_user>` là tài khoản quản trị MySQL (tài khoản app ở prod không có `ALTER`, còn `mysqldump` 8.0.21+ cần `PROCESS`); chỉ chạy tiếp khi lệnh dump thành công (mã thoát 0, file khác rỗng – lệnh gộp bash/PowerShell có sẵn trong TRIEN_KHAI.md) (`--protocol=TCP` để đi đúng host/port trong `DB_URL`, không lạc sang Unix socket). **Dừng hết instance bản cũ** trước khi xoay mật khẩu admin: bản cũ còn ghi cột `password` khi lưu hồ sơ.

**0. Nâng cấp DB tạo từ `schema.sql` bản cũ (Phase 0)**

Bản cũ thiếu `users.phone`, `users.dob`, `users.is_active`, `events.cancel_deadline_hours` → profile `prod` (`ddl-auto=validate`) sẽ từ chối khởi động; đồng thời cột thời gian là `DATETIME` (giây) thay vì `DATETIME(6)`. Chạy script idempotent `backend/db/upgrade-legacy-schema.sql` (thêm cột nếu thiếu qua `information_schema` + `PREPARE`, không cần `DELIMITER`):

```bash
mysql --protocol=TCP -h <host> -P <port> -u <admin_user> -p <db> -e "source backend/db/upgrade-legacy-schema.sql"   # chỉ sau khi sao lưu thành công
```

Mỗi khi entity đổi cột ở các Phase sau: cập nhật **cả** `schema.sql` (DB mới) **và** thêm bước tương ứng vào script nâng cấp (DB cũ).

**1. Bảng phân công và gán dữ liệu cũ (Phase 4)**

```sql
CREATE TABLE IF NOT EXISTS event_staff (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  event_id BIGINT NOT NULL,
  user_id BIGINT NOT NULL,
  CONSTRAINT uq_event_staff UNIQUE (event_id, user_id),
  CONSTRAINT fk_event_staff_event FOREIGN KEY (event_id) REFERENCES events(id),
  CONSTRAINT fk_event_staff_user  FOREIGN KEY (user_id)  REFERENCES users(id)
);

-- Đánh dấu các bước dữ liệu CHỈ được chạy một lần (bảng thường, Hibernate validate bỏ qua)
CREATE TABLE IF NOT EXISTS schema_migrations (
  id VARCHAR(100) PRIMARY KEY,
  applied_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6)
);

-- Giữ hành vi cũ: mọi organizer hiện có được gán vào mọi sự kiện hiện có – CHỈ LẦN ĐẦU.
-- Chạy lại script sau khi admin đã gỡ organizer khỏi sự kiện sẽ KHÔNG gán lại (giữ quyết định thu hồi quyền).
START TRANSACTION;
INSERT IGNORE INTO event_staff (event_id, user_id)
SELECT e.id, u.id FROM events e CROSS JOIN users u
WHERE u.role = 'ORGANIZER'
  AND NOT EXISTS (SELECT 1 FROM schema_migrations m WHERE m.id = 'phase4-event-staff-backfill');
INSERT IGNORE INTO schema_migrations (id) VALUES ('phase4-event-staff-backfill');
COMMIT;
```

**2. Chuyển ảnh cũ ra khỏi gốc `uploads/` (Phase 4)**

Ảnh check-in → thư mục `app.upload.private-dir` (URL `/api/files/checkins/<file>`), ảnh sự kiện → `<app.upload.dir>/events/` (URL `/uploads/events/<file>`). Hai đường dẫn này được tính **từ thư mục làm việc của tiến trình backend** (`./uploads` khi chạy từ `backend/` là `<repo>\backend\uploads`, chạy từ gốc repo là `<repo>\uploads`) hoặc là giá trị tùy chỉnh trong cấu hình – script nhận chúng **tường minh, dạng tuyệt đối** (`$UploadDir`, `$PrivateDir`) và dừng nếu thư mục nguồn không tồn tại; mỗi file trong DB phải có trong `$UploadDir` thì mới được cập nhật URL. **Dừng backend** trong lúc chạy và chỉ khởi động bản Phase 4 sau khi xong. Dùng **đúng database trong `DB_URL`** (`$db`). Thứ tự an toàn cho từng loại: **sao chép** (không di chuyển) → kiểm tra đủ và khớp hash (mọi lỗi đọc/chép đều dừng script) → chuẩn hóa đuôi file theo **nội dung** (`.jpg`/`.png` từ magic bytes – bản cũ giữ nguyên đuôi người dùng gửi, kể cả `.JPG`, `.jpeg` hay không đuôi, mà handler mới chỉ nhận đuôi chuẩn) → cập nhật URL **chỉ cho đúng các dòng có file đã kiểm tra**, qua **file SQL chạy bằng `source` trong một giao dịch** (một lệnh `mysql -e` chứa mọi URL sẽ vượt giới hạn 32 767 ký tự dòng lệnh Windows khi có vài trăm ảnh) → bản gốc **được giữ nguyên** (đúng tên, đuôi, vị trí cũ) cho tới hết thời gian có thể rollback; gốc `uploads/` không còn được phục vụ từ Phase 4 (mục 4.2) nên giữ lại không lộ ảnh. Dừng ở bất kỳ bước nào cũng an toàn: chạy lại script sẽ làm tiếp các dòng còn trỏ `/uploads/<file>`.

**Rollback Phase 4** – chọn theo việc app **đã nhận ghi mới** (đặt vé, hủy, check-in…) sau khi chuyển hay chưa:

- **Chưa mở lại cho người dùng** (backend Phase 4 mới chỉ chạy để kiểm tra R10, R12 nội bộ, không có ghi nghiệp vụ): dừng backend → khôi phục dump DB đã sao lưu **trước** khi chạy script → triển khai lại bản trước Phase 4. URL cũ trong DB trỏ đúng các file gốc còn nguyên chỗ cũ.
- **Đã có ghi mới:** **KHÔNG** khôi phục dump (sẽ mất mọi booking/hủy/check-in từ lúc chuyển – trái nguyên tắc “không xóa dữ liệu”). Thay vào đó chạy **script đảo ngược** dưới đây rồi triển khai lại bản trước Phase 4. Bảng/cột Phase 4 thêm (`event_staff`, `schema_migrations`) giữ nguyên – bản cũ không đọc tới. Ảnh sự kiện `/uploads/events/<file>` **không cần** đổi: bản cũ phục vụ cả cây `/uploads/**`. Chỉ ảnh check-in (URL `/api/files/checkins/<file>`, file trong thư mục private) phải đưa về gốc `uploads/` và URL `/uploads/<file>` – kể cả ảnh của các check-in **mới** sau khi chuyển.

```powershell
# Đảo ngược ảnh check-in Phase 4, GIỮ mọi dữ liệu mới. Dừng backend trước; dùng lại $db, $conn, $UploadDir, $PrivateDir ở trên.
$ErrorActionPreference = 'Stop'
$files = mysql @conn -N -D $db -e "SELECT SUBSTRING_INDEX(photo_url,'/',-1) FROM check_ins WHERE photo_url LIKE '/api/files/checkins/%'"
if ($LASTEXITCODE -ne 0) { throw "Không đọc được check_ins.photo_url từ database $db" }
$files = @($files | Where-Object { $_ } | Sort-Object -Unique)
$bad = @(); $ok = @()
foreach ($f in $files) {                                        # 1. SAO CHÉP về gốc uploads/ + kiểm tra hash
  if ($f -notmatch '^[A-Za-z0-9._-]+$') { $bad += "$f (tên file không hợp lệ)"; continue }
  $src = Join-Path $PrivateDir $f; $dst = Join-Path $UploadDir $f
  if (-not (Test-Path -LiteralPath $src -PathType Leaf)) { $bad += "$f (không có trong $PrivateDir)"; continue }
  Copy-Item -LiteralPath $src $dst -Force                       # trùng tên với bản gốc cũ = cùng nội dung ảnh
  if ((Get-FileHash -LiteralPath $src).Hash -ne (Get-FileHash -LiteralPath $dst).Hash) { $bad += "$f (bản sao không khớp)"; continue }
  $ok += $f
}
if ($bad.Count -gt 0) { throw "KHÔNG cập nhật DB. Lỗi: $($bad -join '; ')" }
if ($ok.Count -gt 0) {                                          # 2. UPDATE trong MỘT giao dịch (file SQL + source)
  $sql = New-TemporaryFile
  [System.IO.File]::WriteAllLines($sql.FullName, [string[]](@('START TRANSACTION;') +
      @($ok | ForEach-Object { "UPDATE check_ins SET photo_url = '/uploads/$_' WHERE photo_url = '/api/files/checkins/$_';" }) +
      @('COMMIT;')))
  mysql @conn -D $db -e "source $($sql.FullName -replace '\\', '/')"
  $code = $LASTEXITCODE; Remove-Item $sql
  if ($code -ne 0) { throw "UPDATE thất bại, đã rollback – DB vẫn trỏ /api/files/checkins/; sửa lỗi rồi chạy lại" }
}
"Đã đưa $($ok.Count) ảnh check-in về $UploadDir. Giờ có thể triển khai lại bản trước Phase 4."
```

Chỉ xóa bản gốc (theo danh sách script chuyển ghi ra) sau khi hết thời gian rollback và đã kiểm tra R10, R12.

```powershell
# Một lần: lưu thông tin đăng nhập quản trị (mã hóa) để script không hỏi mật khẩu ở mỗi lệnh
#   mysql_config_editor set --login-path=eventqr-admin --host=<host> --port=<port> --user=<admin_user> --password
$ErrorActionPreference = 'Stop'                    # Copy-Item / Get-FileHash lỗi → dừng, không chạy UPDATE
$db   = '<db>'                                     # tên database trong DB_URL
$conn = @('--login-path=eventqr-admin', '--protocol=TCP')
# ĐÚNG thư mục server dùng (tuyệt đối): app.upload.dir và app.upload.private-dir, tính từ thư mục làm việc của backend
$UploadDir  = '<đường dẫn tuyệt đối của app.upload.dir>'          # vd. D:\EventQR\backend\uploads
$PrivateDir = '<đường dẫn tuyệt đối của app.upload.private-dir>'  # vd. D:\EventQR\backend\private-uploads\checkins
foreach ($d in @($UploadDir, $PrivateDir)) {
  if (-not [System.IO.Path]::IsPathRooted($d)) { throw "Cần đường dẫn tuyệt đối: $d" }
}
if (-not (Test-Path -LiteralPath $UploadDir -PathType Container)) { throw "Không thấy thư mục upload: $UploadDir" }

function Move-LegacyUploads([string]$Table, [string]$Column, [string]$DestDir, [string]$NewPrefix) {
  New-Item -ItemType Directory -Force $DestDir | Out-Null
  # Chỉ các URL ở GỐC /uploads/ (không có thư mục con)
  $files = mysql @conn -N -D $db -e "SELECT SUBSTRING_INDEX($Column,'/',-1) FROM $Table WHERE $Column LIKE '/uploads/%' AND $Column NOT LIKE '/uploads/%/%'"
  if ($LASTEXITCODE -ne 0) { throw "Không đọc được $Table.$Column từ database $db" }
  $files = @($files | Where-Object { $_ } | Sort-Object -Unique)
  $bad = @()
  $renamed = @{}                                                # tên cũ → tên mới (đuôi chuẩn theo NỘI DUNG file)
  foreach ($f in $files) {                                      # 1. SAO CHÉP + kiểm tra (bản gốc giữ nguyên)
    if ($f -notmatch '^[A-Za-z0-9._-]+$') { $bad += "$f (tên file không hợp lệ)"; continue }   # cũng chặn ký tự lạ vào SQL
    $src = Join-Path $UploadDir $f
    if (-not (Test-Path -LiteralPath $src -PathType Leaf)) { $bad += "$f (không có trong $UploadDir)"; continue }
    # Bản cũ giữ nguyên đuôi người dùng gửi (.JPG, .jpeg, không đuôi…) → chuẩn hóa theo magic bytes
    $fs = [System.IO.File]::OpenRead($src); $h = New-Object byte[] 8; $n = $fs.Read($h, 0, 8); $fs.Close()
    if ($n -ge 8 -and $h[0] -eq 0x89 -and $h[1] -eq 0x50 -and $h[2] -eq 0x4E -and $h[3] -eq 0x47) { $ext = '.png' }
    elseif ($n -ge 3 -and $h[0] -eq 0xFF -and $h[1] -eq 0xD8 -and $h[2] -eq 0xFF) { $ext = '.jpg' }
    else { $bad += "$f (không phải ảnh JPEG/PNG)"; continue }
    $new = [System.IO.Path]::GetFileNameWithoutExtension($f) + $ext
    if ($renamed.Values -contains $new) { $bad += "$f (trùng tên đích $new với file khác)"; continue }
    $dst = Join-Path $DestDir $new
    Copy-Item $src $dst -Force
    $h1 = (Get-FileHash $src).Hash; $h2 = (Get-FileHash $dst).Hash
    if (-not $h1 -or $h1 -ne $h2) { $bad += "$f (bản sao không khớp)"; continue }
    $renamed[$f] = $new
  }
  if ($bad.Count -gt 0) { throw "${Table}: KHÔNG cập nhật, uploads giữ nguyên. Lỗi: $($bad -join '; ')" }
  if ($renamed.Count -eq 0) { return @() }
  # 2. UPDATE từng dòng đã kiểm tra, ghi vào FILE SQL rồi chạy bằng `source` trong MỘT giao dịch
  #    (không có giới hạn độ dài dòng lệnh Windows; lỗi giữa chừng → mysql thoát, giao dịch không COMMIT)
  $sql = New-TemporaryFile
  $lines = @('START TRANSACTION;') +
           @($renamed.GetEnumerator() | ForEach-Object { "UPDATE $Table SET $Column = '$NewPrefix$($_.Value)' WHERE $Column = '/uploads/$($_.Key)';" }) +
           @('COMMIT;')
  [System.IO.File]::WriteAllLines($sql.FullName, $lines)
  mysql @conn -D $db -e "source $($sql.FullName -replace '\\', '/')"
  $code = $LASTEXITCODE; Remove-Item $sql
  if ($code -ne 0) { throw "${Table}: UPDATE thất bại, đã rollback – uploads giữ nguyên, DB vẫn trỏ ảnh cũ; sửa lỗi rồi chạy lại" }
  return @($renamed.Keys)
}

$events   = Move-LegacyUploads 'events'    'image_url' (Join-Path $UploadDir 'events') '/uploads/events/'
$checkins = Move-LegacyUploads 'check_ins' 'photo_url' $PrivateDir                  '/api/files/checkins/'

# 3. KHÔNG xóa bản gốc (cần cho rollback: dump DB cũ trỏ đúng các file này). Ghi danh sách để dọn về sau.
$moved = [string[]](@($events) + @($checkins))
if ($moved.Count -gt 0) {
  $list = Join-Path (Split-Path $UploadDir -Parent) ("legacy-uploads-migrated-" + (Get-Date -Format 'yyyyMMdd-HHmmss') + ".txt")
  [System.IO.File]::WriteAllLines($list, $moved)
  "Đã chuyển $($moved.Count) file; bản gốc giữ nguyên. Danh sách: $list"
}
# Hết thời gian rollback (đã kiểm tra R10, R12), dọn bản gốc:
#   Get-Content $list | ForEach-Object { Remove-Item -LiteralPath (Join-Path $UploadDir $_) }
```

**3. Vé cũ (Phase 5):** chạy backend một lần với `--app.migration.harden-tickets=true` (mục 5.6).

**4. Đổi mật khẩu admin mặc định (Phase 3):** đăng nhập `admin@gmail.com` rồi gọi `PUT /api/users/me/password`.

---

### Thứ tự triển khai khuyến nghị

```
Phase 0 → 1 → 2 → 3 → 4 (+ Phụ lục B.1, B.2) → 5 (+ B.3) → 6 → 7 → 8
```

Sau mỗi bước: `mvn test` → chạy R1–R14 trên emulator → commit với thông điệp `security(phase-N): ...`.
