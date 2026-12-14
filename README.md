<h1 align="center">Hệ Thống Bán Vé & Quét Mã QR Check-in Sự Kiện 🎟️</h1>

<p align="center">
  Một nền tảng quản lý sự kiện và soát vé số hóa toàn diện, chuyên nghiệp được xây dựng bằng <strong>Flutter (Mobile App)</strong> và <strong>Java (Spring Boot 3)</strong>, kết hợp cơ sở dữ liệu <strong>MySQL</strong>. Hệ thống hỗ trợ vòng đời sự kiện từ khâu mở bán vé, cấp phát mã QR định danh duy nhất đến quy trình soát vé thời gian thực bằng camera chống gian lận.
</p>

<p align="center">
  <img src="https://img.shields.io/badge/Flutter-02569B?style=for-the-badge&logo=flutter&logoColor=white" alt="Flutter" />
  <img src="https://img.shields.io/badge/Dart-0175C2?style=for-the-badge&logo=dart&logoColor=white" alt="Dart" />
  <img src="https://img.shields.io/badge/Java_17-ED8B00?style=for-the-badge&logo=openjdk&logoColor=white" alt="Java 17" />
  <img src="https://img.shields.io/badge/Spring_Boot_3-6DB33F?style=for-the-badge&logo=spring&logoColor=white" alt="Spring Boot 3" />
  <img src="https://img.shields.io/badge/MySQL-4479A1?style=for-the-badge&logo=mysql&logoColor=white" alt="MySQL" />
  <img src="https://img.shields.io/badge/JWT-black?style=for-the-badge&logo=JSON%20web%20tokens" alt="JWT" />
  <img src="https://img.shields.io/badge/Swagger_OpenAPI-85EA2D?style=for-the-badge&logo=swagger&logoColor=black" alt="Swagger" />
</p>

---

## 🌟 Kịch Bản & Chức Năng Nổi Bật

Hệ thống được thiết kế theo mô hình **End-to-End Event Management**, phục vụ trọn vẹn 3 đối tượng người dùng với các tính năng cốt lõi sau:

1. **Khám Phá & Chi Tiết Sự Kiện (Events Explorer)**
   - **Mô tả:** Nơi người tham gia lướt xem các sự kiện âm nhạc, hội thảo, thể thao sắp diễn ra.
   - **Tính năng:** Hiển thị danh sách sự kiện trực quan kèm ảnh bìa (banner/thumbnail), thời gian, địa điểm tổ chức, giá vé và số lượng vé còn lại theo thời gian thực. Hỗ trợ tìm kiếm, phân trang và xem chi tiết lịch trình.

2. **Đặt Vé & Cấp Mã QR Tức Thì (Ticket Booking & Dynamic QR)**
   - **Mô tả:** Trải nghiệm đặt vé một chạm nhanh chóng và minh bạch.
   - **Tính năng:** Người dùng chọn sự kiện và số lượng vé muốn đăng ký. Hệ thống tự động kiểm tra số lượng vé còn lại trong kho, tạo đơn đặt vé (Booking) và tự động sinh mã vé duy nhất (**Unique Ticket Code**) kèm chuỗi mã hóa QR bảo mật cho từng vé.

3. **Ví Vé Điện Tử (My Tickets Wallet)**
   - **Mô tả:** Lưu trữ toàn bộ vé đã mua của người dùng ngay trên ứng dụng di động.
   - **Tính năng:** Xem danh sách vé đã mua phân loại theo trạng thái (**VALID** - Còn hiệu lực, **USED** - Đã check-in, **CANCELLED** - Đã hủy). Mỗi vé tích hợp sẵn mã QR độ nét cao sẵn sàng đưa cho Ban tổ chức quét tại cửa kiểm soát.

4. **Quét Mã QR Soát Vé Thời Gian Thực (Organizer QR Scanner)**
   - **Mô tả:** Dành riêng cho Ban tổ chức sự kiện tại cổng vào (Check-in Gate).
   - **Tính năng:** Tích hợp trực tiếp Camera di động để quét mã QR siêu tốc. Hiển thị thông tin người sở hữu vé, loại vé và sự kiện trước khi xác nhận.

5. **Cơ Chế Chống Gian Lận & Quét Trùng Lặp (Double Check-in Prevention) 🛡️**
   - **Mô tả:** Ngăn chặn tuyệt đối việc chia sẻ ảnh chụp màn hình mã QR hoặc dùng 1 vé cho nhiều người vào cửa.
   - **Tính năng:** Khi quét mã thành công, trạng thái vé ngay lập tức chuyển từ `VALID` sang `USED`. Nếu mã QR này được quét lại lần thứ 2, hệ thống lập tức hiển thị cảnh báo **ĐỎ: "VÉ ĐÃ ĐƯỢC SỬ DỤNG"** kèm thông tin thời gian và nhân viên đã check-in trước đó.

6. **Lịch Sử & Nhật Ký Soát Vé (Check-in Audit Log)**
   - **Mô tả:** Minh bạch dữ liệu vào cổng cho Ban tổ chức và Quản trị viên.
   - **Tính năng:** Ghi nhận nhật ký từng lượt quét: Mã vé, người quét, thời điểm check-in (chính xác đến từng giây), trạng thái thành công/thất bại và ghi chú tại cổng.

7. **Phân Quyền Hệ Thống Đa Tầng (Role-Based Access Control - RBAC)**
   - **Mô tả:** Quản lý truy cập chặt chẽ với 3 vai trò độc lập:
     - **ADMIN:** Quản lý toàn bộ hệ thống, phân quyền Ban tổ chức (Organizer), giám sát danh sách sự kiện và người dùng.
     - **ORGANIZER:** Quản lý sự kiện phụ trách, sử dụng máy quét QR tại cổng, theo dõi danh sách người tham dự (Attendees).
     - **USER:** Đăng ký tài khoản, mua vé, quản lý ví vé cá nhân.

8. **Tự Động Khởi Tạo Dữ Liệu (Data Seeder - "Clone & Play")**
   - Khi khởi động lần đầu, hệ thống tự động phát hiện và sinh sẵn tài khoản Quản trị viên mặc định (`admin@gmail.com` / `admin123`) giúp bạn trải nghiệm ngay mà không cần cấu hình thủ công.

---

## 🛠 Công Nghệ Sử Dụng

### Frontend (Mobile App)
- **Nền tảng**: Flutter (SDK 3.x) & Ngôn ngữ Dart
- **Điều hướng (Routing)**: Navigator & Custom App Router
- **Xử lý Camera & Quét mã**: `mobile_scanner`
- **Lưu trữ bảo mật**: `flutter_secure_storage` (JWT mã hóa AES-GCM, khóa nằm trong Android Keystore / iOS Keychain)
- **Giao tiếp mạng**: HTTP Client chuẩn hóa với cấu trúc Repository Pattern
- **Thiết kế giao diện**: Material 3 Design, Theme tùy biến sang trọng

### Backend (RESTful API)
- **Nền tảng**: Java (JDK 17+)
- **Framework**: Spring Boot 3.2.4
- **Truy xuất dữ liệu**: Spring Data JPA & Hibernate ORM
- **Cơ sở dữ liệu**: MySQL (phiên bản 8.0+)
- **Bảo mật & Phân quyền**: Spring Security, JSON Web Tokens (JJWT 0.12.5), Mã hóa mật khẩu BCrypt
- **Quản lý Uploads**: Spring Multipart File Storage (hỗ trợ upload ảnh bìa sự kiện và avatar)
- **Tài liệu API**: SpringDoc OpenAPI / Swagger UI (OpenAPI 3)
- **Tiện ích**: Project Lombok, Bean Validation

---

## 🚀 Hướng Dẫn Cài Đặt & Chạy Test

Làm theo các bước dưới đây để chạy và kiểm thử toàn bộ hệ sinh thái EventQR trên máy tính của bạn.

### Yêu Cầu Hệ Thống (Prerequisites)
- [Java Development Kit (JDK 17 trở lên)](https://adoptium.net/).
- [MySQL Server (8.0+)](https://dev.mysql.com/downloads/installer/).
- [Flutter SDK (3.x)](https://docs.flutter.dev/get-started/install).
- [Android Studio](https://developer.android.com/studio) hoặc [VS Code](https://code.visualstudio.com/) có cài sẵn Flutter Extension.

---

### Bước 1: Khởi động Backend (Spring Boot & MySQL)

1. **Khởi động dịch vụ MySQL:** Đảm bảo MySQL đang chạy tại cổng mặc định `3306`.
2. **Cấu hình secret (DB + JWT) – không sửa file được commit:**
   - Sao chép `backend/secrets.example.properties` thành `backend/secrets.properties` (file này đã nằm trong `.gitignore`).
   - Điền `DB_USERNAME`, `DB_PASSWORD` (tài khoản MySQL trên máy bạn) và `JWT_SECRET` (sinh bằng `openssl rand -base64 48`). App từ chối khởi động nếu `JWT_SECRET` ngắn hơn 32 byte hoặc trùng một khóa đã công khai trong repo (khóa cũ trong `application.properties`, chuỗi mẫu) – deployment cũ phải sinh khóa mới, mọi token cũ hết hiệu lực.
   - Hoặc đặt các biến môi trường cùng tên (`DB_USERNAME`, `DB_PASSWORD`, `JWT_SECRET`, tùy chọn `DB_URL`) thay cho file.
   - ⚠️ `secrets.properties` được đọc theo **ISO-8859-1** (không phải UTF-8): chỉ dùng ký tự ASCII trong file. Mật khẩu có dấu/ký tự Unicode → đặt bằng **biến môi trường**, hoặc viết dạng escape `\uXXXX` trong file – nếu không, MySQL/admin sẽ nhận một mật khẩu khác với mật khẩu bạn gõ.
   - `DB_USERNAME`, `DB_PASSWORD`, `JWT_SECRET`, `ADMIN_INITIAL_PASSWORD` được dùng **nguyên văn**: các ký tự như `$ { } # :` trong giá trị không bị Spring hiểu là placeholder/biểu thức. (Lưu ý `\` trong file `.properties` vẫn là ký tự escape – viết `\\` cho một dấu `\`.)
   - **Nâng cấp từ bản cũ – bắt buộc đổi tài khoản MySQL:** mật khẩu MySQL của bản cũ nằm trong lịch sử git, **không** chép lại vào `secrets.properties`. Tạo tài khoản riêng cho app và đổi mật khẩu tài khoản cũ (mỗi mật khẩu mới khác nhau). `<backend_host>` là máy **chạy backend** nhìn từ MySQL: `localhost` nếu backend và MySQL cùng máy, còn khác máy thì dùng IP/hostname của máy backend (vd. `'10.0.0.5'`):
     Trong `GRANT ... ON <db>.*`, MySQL coi `_` và `%` trong tên database là **ký tự đại diện** → phải escape bằng `\` (tên mặc định `event_ticket_db` viết thành `` `event\_ticket\_db` ``), nếu không quyền có thể áp lên cả các schema khác có tên khớp mẫu trên cùng server:
     ```sql
     CREATE USER 'eventqr_app'@'<backend_host>' IDENTIFIED BY '<mật khẩu mới>';
     GRANT ALL PRIVILEGES ON `event\_ticket\_db`.* TO 'eventqr_app'@'<backend_host>';   -- dev (ddl-auto=update cần quyền DDL)
     -- prod (ddl-auto=validate) chỉ cần: GRANT SELECT, INSERT, UPDATE, DELETE ON `event\_ticket\_db`.* TO 'eventqr_app'@'<backend_host>';
     ALTER USER 'root'@'localhost' IDENTIFIED BY '<mật khẩu mới khác>';       -- tài khoản có mật khẩu đã lộ (lặp cho mọi host của tài khoản đó)
     ```
     rồi đặt `DB_USERNAME=eventqr_app` và mật khẩu mới vào `secrets.properties`.
   - *Lưu ý: Ở profile mặc định `dev`, không cần tạo trước cơ sở dữ liệu – cờ `createDatabaseIfNotExist=true` tự tạo `event_ticket_db`.*
   - *Chỉ bật **một** profile: `prod` không được bật cùng `dev`/`test` (kể cả qua `spring.profiles.default`) (cấu hình demo của dev sẽ không bị ghi đè) – app dừng ngay khi khởi động.*
   - *Các lệnh `mysql`/`mysqldump` dưới đây dùng `--protocol=TCP` để đi đúng host/port trong `DB_URL` (trên Unix, `-h localhost` mặc định đi qua Unix socket và **bỏ qua** `-P`, có thể trúng nhầm instance khác).*
   - *Tạo lược đồ, sao lưu và nâng cấp dùng **tài khoản quản trị MySQL** (`<admin_user>`, vd. `root` sau khi đã đổi mật khẩu) – **không** dùng `eventqr_app`: tài khoản app ở prod chỉ có quyền đọc/ghi dữ liệu (không `CREATE`/`ALTER`), và `mysqldump` từ MySQL 8.0.21 cần quyền toàn cục `PROCESS`. Chạy các lệnh từ **thư mục gốc repo**.*
   - *Profile `prod` (`SPRING_PROFILES_ACTIVE=prod`) dùng `ddl-auto=validate`: trước lần khởi động đầu tiên phải tạo database **đúng host/tên trong `DB_URL`** rồi nạp lược đồ vào chính database đó:*
     ```bash
     mysql --protocol=TCP -h <host> -P <port> -u <admin_user> -p -e "CREATE DATABASE IF NOT EXISTS <db> CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci"
     mysql --protocol=TCP -h <host> -P <port> -u <admin_user> -p <db> -e "source backend/schema.sql"
     ```
   - *Nâng cấp **tại chỗ** một DB đã tạo từ `schema.sql` bản cũ (thiếu `users.phone/dob/is_active`, `events.cancel_deadline_hours`; cột thời gian `DATETIME` → `DATETIME(6)`): **dừng mọi instance backend trước khi sao lưu** và giữ dừng cho tới khi nâng cấp + kiểm tra xong (nếu app còn nhận ghi, bản dump `--single-transaction` không chứa các ghi sau thời điểm sao lưu – khôi phục khi nâng cấp lỗi sẽ làm mất booking/check-in mới), rồi sao lưu và chạy script idempotent, không mất dữ liệu. Script nâng cấp **chỉ chạy khi bản sao lưu thành công** (mã thoát 0 và file khác rỗng). File sao lưu nằm **ngoài thư mục repo** vì chứa dữ liệu cá nhân và hash mật khẩu, và **mỗi lần chạy một tên mới** (gắn thời gian) để lần chạy lại không ghi đè bản sao lưu tốt trước đó – giữ lại bản cuối cùng đã kiểm tra:*
     ```bash
     # bash
     # mktemp tạo sẵn file quyền 600 (chỉ chủ sở hữu đọc được) – dump chứa dữ liệu người dùng + hash mật khẩu
     BK="$(mktemp "$HOME/eventqr-backup-$(date +%Y%m%d-%H%M%S)-XXXXXX")" \
       && mysqldump --protocol=TCP -h <host> -P <port> -u <admin_user> -p --single-transaction --no-tablespaces \
               --result-file="$BK" <db> \
       && test -s "$BK" \
       && mysql --protocol=TCP -h <host> -P <port> -u <admin_user> -p <db> -e "source backend/db/upgrade-legacy-schema.sql"
     ```
     ```powershell
     # PowerShell (dùng --result-file thay cho ">" để không bị đổi mã hóa file; thư mục $HOME trên Windows
     # mặc định chỉ chủ tài khoản truy cập được – nếu đổi nơi lưu, chọn thư mục riêng tư tương tự)
     # Tên duy nhất (thời gian + chuỗi ngẫu nhiên) và tạo file ĐỘC QUYỀN: nếu đã tồn tại thì New-Item báo lỗi,
     # nên một lần chạy lỗi không bao giờ ghi đè bản sao lưu tốt trước đó (tương đương mktemp của bash)
     $BK = Join-Path $HOME ("eventqr-backup-{0}-{1}.sql" -f (Get-Date -Format yyyyMMdd-HHmmss), [guid]::NewGuid().ToString('N').Substring(0, 8))
     New-Item -ItemType File -Path $BK -ErrorAction Stop | Out-Null
     mysqldump --protocol=TCP -h <host> -P <port> -u <admin_user> -p --single-transaction --no-tablespaces --result-file="$BK" <db>
     if ($LASTEXITCODE -eq 0 -and (Test-Path $BK) -and (Get-Item $BK).Length -gt 0) {
       mysql --protocol=TCP -h <host> -P <port> -u <admin_user> -p <db> -e "source backend/db/upgrade-legacy-schema.sql"
     } else { Write-Error "Sao lưu thất bại – KHÔNG chạy nâng cấp" }
     ```
   - *Profile `prod` không tự tạo admin với mật khẩu mặc định: **bắt buộc** đặt `ADMIN_INITIAL_PASSWORD` cho lần khởi động đầu tiên trên DB mới – thiếu thì app dừng lại (profile `dev` dùng `admin123` nếu không đặt). Mật khẩu không bao giờ được ghi ra log.*
   - *Nâng cấp DB cũ lên `prod` (admin còn dùng `admin123`): app sẽ từ chối khởi động cho tới khi xoay mật khẩu. **Dừng hết các instance bản cũ trước khi xoay** (không nâng cấp cuốn chiếu qua thay đổi này): bản cũ vẫn ghi cả cột `password` khi lưu hồ sơ nên có thể ghi đè lại mật khẩu demo sau khi đã xoay. Sau đó khởi động **một lần** (mọi phiên đăng nhập cũ của tài khoản đó tự hết hiệu lực) với `ADMIN_EMAIL=<email admin đó>`, `ADMIN_INITIAL_PASSWORD=<mật khẩu mới>` và `ADMIN_RESET_PASSWORD=true` (lặp lại cho từng admin còn dùng mật khẩu demo, kể cả tài khoản đang bị khóa; xoay mật khẩu luôn cần `ADMIN_INITIAL_PASSWORD` tường minh, kể cả ở `dev`), sau đó gỡ `ADMIN_RESET_PASSWORD` khỏi cấu hình.*
   - *Ảnh upload (`backend/uploads/`) không còn nằm trong git: khi cập nhật một máy đã có dữ liệu, hãy sao lưu thư mục này trước khi `git pull` rồi chép lại sau đó (xem `KE_HOACH_BAO_MAT.md`, mục 0.2).*
3. **Tạo chứng chỉ HTTPS cho dev (một lần trên mỗi máy, chỉ cần JDK):**
   ```powershell
   powershell -ExecutionPolicy Bypass -File backend/scripts/make-dev-cert.ps1
   # chạy app trên điện thoại thật: thêm IP LAN của máy tính (xem bằng ipconfig)
   powershell -ExecutionPolicy Bypass -File backend/scripts/make-dev-cert.ps1 -LanIp 192.168.1.15
   ```
   Khóa server nằm ở `backend/certs/`, chứng chỉ CA công khai nằm ở `event_ticket_app/assets/certs/`; cả hai đã `.gitignore`. Mỗi lần chạy sinh CA mới → khởi động lại backend và build lại app. Chứng chỉ có hạn 397 ngày. Chạy Flutter **web**: thêm `-TrustBrowser` để trình duyệt tin CA này.
4. **Chạy Server** (từ thư mục `backend`):
   ```powershell
   $env:SPRING_PROFILES_ACTIVE = 'dev,https'
   mvn spring-boot:run
   ```
5. **Kiểm tra khởi động:**
   - Backend chạy tại `https://localhost:8443`; cổng HTTP 8080 không mở.
   - Lần đầu chạy profile `dev` trên DB trống, log xuất hiện dòng `Đã tạo tài khoản ADMIN admin@gmail.com ...`
     (mật khẩu demo `admin123` – hãy đổi sau khi đăng nhập; mật khẩu không được in ra log).
   - Swagger UI: `https://localhost:8443/swagger-ui/index.html`.
   - *Không muốn dùng HTTPS khi dev: bỏ `https` khỏi profile (server về `http://localhost:8080`) và chạy app với `--dart-define=API_BASE_URL=http://10.0.2.2:8080`. Bản release luôn bắt buộc HTTPS.*

> **Kết nối MySQL** mặc định dùng `sslMode=REQUIRED` (MySQL 8 tự sinh chứng chỉ). Nếu bạn tự đặt `DB_URL`, hãy thay `useSSL=false&allowPublicKeyRetrieval=true` bằng `sslMode=REQUIRED`; DB ở máy khác nên dùng `sslMode=VERIFY_CA` kèm truststore.

#### Production

Để reverse proxy lo TLS, backend chỉ nghe `127.0.0.1:8080` (mặc định của profile `prod`). Ví dụ Caddyfile, tự xin chứng chỉ Let's Encrypt:

```
api.ten-mien-cua-ban.vn {
    reverse_proxy 127.0.0.1:8080
}
```

Proxy nằm ở máy hoặc container khác: đặt `SERVER_ADDRESS` (địa chỉ backend lắng nghe) và `TRUSTED_PROXIES` (regex IP của proxy); thiếu `TRUSTED_PROXIES` thì audit log và giới hạn đăng nhập sẽ thấy mọi người dùng chung một IP là IP của proxy. Có bản web thì đặt `CORS_ALLOWED_ORIGINS=https://<domain web>` (mặc định prod không cho origin nào).

---

### Bước 2: Khởi động Frontend (Flutter Mobile App)

1. Mở một cửa sổ Terminal mới, di chuyển vào thư mục `event_ticket_app`:
   ```bash
   cd event_ticket_app
   ```

2. Tải toàn bộ các gói thư viện phụ thuộc:
   ```bash
   flutter pub get
   ```

3. **Khởi chạy ứng dụng** (địa chỉ server truyền qua `--dart-define`, không sửa code):
   ```bash
   # Máy ảo Android: mặc định https://10.0.2.2:8443
   flutter run
   # Điện thoại thật cùng Wi-Fi (IP phải có trong chứng chỉ, xem -LanIp ở Bước 1)
   flutter run --dart-define=API_BASE_URL=https://192.168.1.15:8443
   ```

4. **Build bản phát hành:**
   - Tạo khóa ký một lần, cất **ngoài** repo và sao lưu (mất khóa là không phát hành được bản cập nhật):
     ```bash
     keytool -genkeypair -v -keystore <đường dẫn>/eventqr-release.jks -alias upload -keyalg RSA -keysize 2048 -validity 10000
     ```
   - Tạo `event_ticket_app/android/key.properties` (đã `.gitignore`; đường dẫn dùng dấu `/`):
     ```properties
     storeFile=D:/keys/eventqr-release.jks
     storePassword=...
     keyAlias=upload
     keyPassword=...
     ```
   - Build:
     ```bash
     flutter build apk --release --dart-define=API_BASE_URL=https://api.ten-mien-cua-ban.vn --obfuscate --split-debug-info=build/symbols
     ```
   - Thiếu `key.properties` thì APK không được ký và không cài được; thiếu `API_BASE_URL` thì app dừng ngay khi mở. Bản release không tin CA dev.

---

### 🧪 Kịch Bản Kiểm Thử (Test Scenario Chi Tiết)

Để kiểm chứng toàn bộ luồng nghiệp vụ của hệ thống, bạn hãy thực hiện theo 6 bước sau:

1. **Đăng nhập quyền Admin**: 
   - Đăng nhập bằng tài khoản: `admin@gmail.com` / `admin123`.
   - Vào mục **Admin Dashboard**: Xem danh sách người dùng, tạo mới một tài khoản với vai trò **ORGANIZER** (Ban tổ chức).
2. **Đăng ký tài khoản Khách hàng (User)**:
   - Đăng xuất tài khoản Admin, chọn "Đăng ký" tài khoản mới (Ví dụ: `user1@gmail.com` / `Passw0rd123`; mật khẩu tối thiểu 8 ký tự, có cả chữ và số).
   - Vào tab **Hồ sơ (Profile)** để cập nhật thông tin cá nhân.
3. **Lướt xem sự kiện & Đặt vé (Booking)**:
   - Tại trang chủ **Events**, chọn một sự kiện bất kỳ (Ví dụ: Đêm nhạc Rock, Workshop Công nghệ).
   - Bấm nút **Đặt vé ngay**.
   - Chuyển sang tab **Vé của tôi (My Tickets)**: Bạn sẽ thấy vé vừa mua xuất hiện kèm một **Mã QR** định danh duy nhất.
4. **Kiểm thử Quét mã QR vào cổng (Check-in)**:
   - Đăng xuất và đăng nhập bằng tài khoản **ORGANIZER** đã tạo ở Bước 1.
   - Bấm vào biểu tượng **Máy quét QR (Scanner)** để kích hoạt Camera.
   - Hướng camera vào mã QR trên máy của Khách hàng: Màn hình lập tức hiển thị thông tin vé hợp lệ (Màu xanh lá) -> Bấm **Xác nhận Check-in**.
5. **Kiểm thử Chống gian lận (Double Check-in Test)**:
   - Dùng camera quét lại **chính mã QR vừa check-in xong**.
   - Màn hình lập tức báo lỗi cảnh báo **Màu đỏ: "VÉ ĐÃ SỬ DỤNG"** kèm mốc thời gian đã vào cửa trước đó.
6. **Xem lịch sử soát vé**:
   - Vào tab **Lịch sử (History)** của Organizer để xem toàn bộ danh sách khách tham dự đã check-in thành công.

---

## 📂 Cấu Trúc Thư Mục Dự Án

```
EventQR/
├── backend/                                   # Mã nguồn máy chủ Spring Boot (Java 17)
│   ├── src/main/java/com/eventqr/backend/
│   │   ├── component/                         # Bộ tạo dữ liệu tự động (DataSeeder)
│   │   ├── config/                            # Cấu hình CORS, OpenAPI/Swagger, Web MVC
│   │   ├── controller/                        # REST Controllers (Auth, Event, Booking, CheckIn, Ticket...)
│   │   ├── dto/                               # Data Transfer Objects (Request/Response)
│   │   ├── entity/                            # Các thực thể cơ sở dữ liệu (User, Event, Ticket, CheckIn...)
│   │   │   └── enums/                         # Enum định danh: Role, BookingStatus, TicketStatus, EventStatus
│   │   ├── exception/                         # Xử lý lỗi toàn cục (GlobalExceptionHandler, ErrorCode)
│   │   ├── repository/                        # Spring Data JPA Repositories tương tác với MySQL
│   │   ├── security/                          # Cấu hình Spring Security, JWT Filter, Custom UserDetails
│   │   └── service/                           # Xử lý nghiệp vụ chính (Business Logic)
│   ├── src/main/resources/
│   │   └── application.properties             # Cấu hình kết nối MySQL, JWT Secret, File Upload
│   └── pom.xml                                # Quản lý các thư viện Maven
│
├── event_ticket_app/                          # Mã nguồn ứng dụng di động Flutter
│   ├── lib/
│   │   ├── core/                              # Thành phần dùng chung (Network, Theme, Router, Storage)
│   │   │   ├── config/                        # Cấu hình Base URL API (app_config.dart)
│   │   │   ├── network/                       # API Client xử lý HTTP & Token
│   │   │   └── theme/                         # Màu sắc, font chữ, giao diện
│   │   ├── features/                          # Kiến trúc phân chia theo tính năng (Feature-first)
│   │   │   ├── admin/                         # Màn hình & logic quản trị viên
│   │   │   ├── auth/                          # Đăng nhập, đăng ký, hồ sơ
│   │   │   ├── events/                        # Danh sách & chi tiết sự kiện
│   │   │   ├── booking/                       # Luồng đặt vé
│   │   │   ├── tickets/                       # Ví vé cá nhân & hiển thị mã QR
│   │   │   └── organizer/                     # Màn hình quét mã QR & lịch sử soát vé
│   │   └── main.dart                          # Điểm khởi chạy của ứng dụng Flutter
│   └── pubspec.yaml                           # Quản lý thư viện phụ thuộc của Flutter
│
└── README.md                                  # Tài liệu hướng dẫn dự án
```

---

<p align="center">
  Được phát triển với niềm đam mê dành cho công nghệ và trải nghiệm sự kiện hiện đại. 🚀
</p>