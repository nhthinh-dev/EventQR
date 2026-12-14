# Cấu hình nâng cao, nâng cấp và triển khai

Người mới chỉ cần chạy thử thì đọc [README.md](README.md) là đủ. File này dành cho người nâng cấp một DB đã có dữ liệu, đưa lên production, hoặc build bản phát hành.

Mục lục: [Cấu hình và nâng cấp lược đồ](#1-cấu-hình-chi-tiết-và-nâng-cấp-lược-đồ) · [Nâng cấp DB đã có lên bản bảo mật](#2-nâng-cấp-db-đã-có-lên-bản-bảo-mật-phase-25) · [MySQL qua TLS](#3-mysql-qua-tls) · [Production](#4-production) · [Build bản phát hành](#5-build-bản-phát-hành)

## 1. Cấu hình chi tiết và nâng cấp lược đồ

Các giá trị đặt trong `backend/secrets.properties` (sao chép từ `secrets.example.properties`) hoặc trong biến môi trường:

- Các khóa chính: `DB_USERNAME`, `DB_PASSWORD`, `JWT_SECRET`, tùy chọn `DB_URL`.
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

App từ chối khởi động nếu `JWT_SECRET` ngắn hơn 32 byte hoặc trùng một khóa đã công khai trong repo.

## 2. Nâng cấp DB đã có lên bản bảo mật (Phase 2–5)

Áp dụng cho DB đã dùng trước khi có các bản cập nhật bảo mật. Bỏ qua bước này thì organizer không thấy sự kiện cũ và ảnh cũ không hiện. Chạy từ thư mục gốc repo, theo đúng thứ tự:

1. **Dừng backend và sao lưu DB** (lệnh sao lưu ở mục 1). Chỉ đi tiếp khi sao lưu thành công.
2. Chạy các script; chạy lại nhiều lần vẫn an toàn:
   ```powershell
   mysql --protocol=TCP -h <host> -P <port> -u <admin_user> -p <db> -e "source backend/db/upgrade-legacy-schema.sql; source backend/db/upgrade-phase2.sql; source backend/db/upgrade-phase3.sql; source backend/db/upgrade-phase4.sql; source backend/db/upgrade-phase5.sql"
   ```
3. Chuyển ảnh cũ sang vị trí mới (đường dẫn tuyệt đối tới thư mục backend đang dùng; bản gốc được giữ lại):
   ```powershell
   mysql_config_editor set --login-path=eventqr-admin --host=<host> --port=<port> --user=<admin_user> --password
   powershell -ExecutionPolicy Bypass -File backend\db\migrate-uploads-phase4.ps1 -Database <db> -UploadDir <repo>\backend\uploads -PrivateDir <repo>\backend\private-uploads\checkins
   ```
4. Cài app mới cho mọi người, rồi mới bật QR động: đặt `QR_ISSUE_SECRETS=true` và khởi động backend **một lần** với `--app.migration.harden-tickets=true` để nâng cấp vé cũ. App bản cũ không hiện được QR động.

Cách quay lui nằm ở Phụ lục B của [KE_HOACH_BAO_MAT.md](KE_HOACH_BAO_MAT.md).

## 3. MySQL qua TLS

Kết nối mặc định dùng `sslMode=REQUIRED` (MySQL 8 tự sinh chứng chỉ). Nếu bạn tự đặt `DB_URL`, hãy thay `useSSL=false&allowPublicKeyRetrieval=true` bằng `sslMode=REQUIRED`; DB ở máy khác nên dùng `sslMode=VERIFY_CA` kèm truststore.

## 4. Production

Để reverse proxy lo TLS, backend chỉ nghe `127.0.0.1:8080` (mặc định của profile `prod`). Ví dụ Caddyfile, tự xin chứng chỉ Let's Encrypt:

```
api.ten-mien-cua-ban.vn {
    reverse_proxy 127.0.0.1:8080
}
```

Proxy nằm ở máy hoặc container khác: đặt `SERVER_ADDRESS` (địa chỉ backend lắng nghe) và `TRUSTED_PROXIES` (regex IP của proxy); thiếu `TRUSTED_PROXIES` thì audit log và giới hạn đăng nhập sẽ thấy mọi người dùng chung một IP là IP của proxy. Có bản web thì đặt `CORS_ALLOWED_ORIGINS=https://<domain web>` (mặc định prod không cho origin nào).

Các biến bắt buộc, cách tạo lược đồ và tài khoản admin đầu tiên: xem mục 1.

## 5. Build bản phát hành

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
