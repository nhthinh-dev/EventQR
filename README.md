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

## 🚀 Hướng Dẫn Chạy Từng Bước (Cho Người Mới)

Clone về chưa chạy được ngay: mật khẩu và chứng chỉ không nằm trong repo, mỗi người tự tạo trên máy mình. Làm đủ các bước dưới đây, lần đầu mất khoảng 30–60 phút, chủ yếu là chờ tải.

> Lệnh viết cho **PowerShell trên Windows**. Dùng macOS/Linux thì xem thêm mục [macOS và Linux](#macos-và-linux).

### Bước 0: Cài phần mềm

| Phần mềm | Phiên bản | Kiểm tra đã cài |
|---|---|---|
| [Git](https://git-scm.com/downloads) | bất kỳ | `git --version` |
| [JDK](https://adoptium.net/) | 17 trở lên | `java -version` |
| [MySQL Server](https://dev.mysql.com/downloads/installer/) | 8.0 trở lên | dịch vụ MySQL đang chạy |
| [Flutter](https://docs.flutter.dev/get-started/install) | 3.35 trở lên | `flutter --version` |
| [Android Studio](https://developer.android.com/studio) | mới nhất | `flutter doctor` không báo lỗi ở mục Android |

- Khi cài MySQL, **ghi lại mật khẩu `root`** để dùng ở Bước 2.
- Trong Android Studio, mở **Device Manager → Create Device** và tạo một máy ảo.
- `flutter doctor` báo thiếu license thì chạy `flutter doctor --android-licenses` và gõ `y`.
- Không cần cài Maven: repo có sẵn `mvnw`, tự tải Maven ở lần chạy đầu.

### Bước 1: Lấy code

```powershell
git clone https://github.com/nhthinh-dev/EventQR.git
cd EventQR
```

### Bước 2: Tạo tài khoản MySQL cho app

Mở **MySQL Workbench** (hoặc *MySQL Command Line Client*), đăng nhập `root` rồi chạy hai lệnh sau. Đổi `MatKhauCuaBan1` thành mật khẩu của bạn, chỉ dùng chữ không dấu và số:

```sql
CREATE USER 'eventqr_app'@'localhost' IDENTIFIED BY 'MatKhauCuaBan1';
GRANT ALL PRIVILEGES ON `event\_ticket\_db`.* TO 'eventqr_app'@'localhost';
```

Không cần tạo database hay bảng, backend tự tạo `event_ticket_db` ở lần chạy đầu.

### Bước 3: Tạo file cấu hình bí mật

```powershell
cd backend
Copy-Item secrets.example.properties secrets.properties

# In ra một khóa ngẫu nhiên, sao chép kết quả
$b = New-Object byte[] 48; [Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($b); [Convert]::ToBase64String($b)

notepad secrets.properties
```

Trong Notepad, sửa hai dòng rồi lưu:

```properties
DB_PASSWORD=MatKhauCuaBan1
JWT_SECRET=<dán khóa vừa in ra>
```

File này đã nằm trong `.gitignore`. **Không commit và không gửi lên nhóm chat**; mỗi người tự tạo file của mình.

### Bước 4: Tạo chứng chỉ HTTPS

Vẫn ở thư mục `backend`:

```powershell
powershell -ExecutionPolicy Bypass -File scripts\make-dev-cert.ps1
```

Chỉ làm một lần trên mỗi máy. Nếu chạy lại, phải khởi động lại backend và chạy lại `flutter run`.

### Bước 5: Chạy backend

```powershell
$env:SPRING_PROFILES_ACTIVE = 'dev,https'
.\mvnw.cmd spring-boot:run
```

Lần đầu mất vài phút để tải thư viện. Khi log có hai dòng sau là xong:

```
Đã tạo tài khoản ADMIN admin@gmail.com ...          (chỉ ở lần chạy đầu)
Tomcat started on port 8443 (https) ...
```

**Để nguyên cửa sổ này.** Muốn dừng thì bấm `Ctrl + C`. Danh sách API: `https://localhost:8443/swagger-ui/index.html` (trình duyệt cảnh báo chứng chỉ là bình thường với bản dev, chọn tiếp tục).

Chạy bằng IntelliJ: trong Run Configuration, đặt biến môi trường `SPRING_PROFILES_ACTIVE=dev,https` và chọn *Working directory* là thư mục `backend`.

### Bước 6: Chạy app

Bật máy ảo trong Android Studio, rồi mở **một cửa sổ PowerShell khác** tại thư mục `EventQR`:

```powershell
cd event_ticket_app
flutter pub get
flutter run
```

Lần đầu build có thể mất 5–15 phút. App mở ra ở màn hình đăng nhập.

### Bước 7: Chạy thử

| # | Vai trò | Làm gì | Kết quả đúng |
|---|---|---|---|
| 1 | ADMIN | Đăng nhập `admin@gmail.com` / `admin123` | Vào Admin Dashboard |
| 2 | ADMIN | Tạo tài khoản vai trò ORGANIZER, mật khẩu `Passw0rd123` | Tài khoản hiện trong danh sách |
| 3 | ADMIN | Tạo sự kiện **bắt đầu sau 1–2 giờ nữa**, chọn organizer vừa tạo | Sự kiện hiện trong tab Events |
| 4 | USER | Đăng xuất, đăng ký tài khoản mới, đặt vé | Vé và mã QR nằm trong "Vé của tôi" |
| 5 | ORGANIZER | Đăng xuất, đăng nhập organizer, bấm "QUÉT MÃ QR CHECK-IN", quét mã hoặc nhập mã vé tay | Hiện thông tin khách |
| 6 | ORGANIZER | Chụp ảnh và xác nhận | Check-in thành công |
| 7 | ORGANIZER | Quét lại vé đó | Báo vé đã được check-in |
| 8 | ADMIN | Mở tab "Nhật ký" | Thấy các lượt đăng nhập, đặt vé, check-in |

- Mật khẩu cần ít nhất 8 ký tự, có cả chữ và số.
- Chỉ check-in được từ 4 giờ trước khi sự kiện bắt đầu đến khi kết thúc.
- **QR động** (đổi mỗi 30 giây, chống chụp màn hình) mặc định tắt. Muốn bật: chạy `$env:QR_ISSUE_SECRETS = 'true'` trước Bước 5, rồi đặt vé mới. Vé có QR động không nhập mã tay được, phải quét.

### Dùng điện thoại thật

Cần khi muốn quét QR bằng camera: máy ảo hiện vé, điện thoại quét. Điện thoại và máy tính phải cùng Wi-Fi.

1. Chạy `ipconfig`, lấy *IPv4 Address* của Wi-Fi, ví dụ `192.168.1.15`.
2. Trong `backend`, tạo lại chứng chỉ có IP đó, rồi khởi động lại backend:
   ```powershell
   powershell -ExecutionPolicy Bypass -File scripts\make-dev-cert.ps1 -LanIp 192.168.1.15
   ```
3. Bật *USB debugging* trên điện thoại, cắm cáp, rồi trong `event_ticket_app` chạy:
   ```powershell
   flutter run --dart-define=API_BASE_URL=https://192.168.1.15:8443
   ```
4. Windows Firewall hỏi thì cho phép Java trên mạng *Private*.

Chạy lại `flutter run` trên cả máy ảo, vì chứng chỉ đã đổi.

### macOS và Linux

Script tạo chứng chỉ chỉ chạy trên Windows, nên dùng HTTP khi dev. Làm Bước 0–3 (tạo khóa bằng `openssl rand -base64 48`, sao chép file bằng `cp`), bỏ Bước 4, rồi:

```bash
# Cửa sổ 1, trong backend/
SPRING_PROFILES_ACTIVE=dev ./mvnw spring-boot:run

# Cửa sổ 2, trong event_ticket_app/
flutter run --dart-define=API_BASE_URL=http://10.0.2.2:8080
```

### Gặp lỗi?

| Thông báo | Nguyên nhân và cách sửa |
|---|---|
| `app.jwt.secret (JWT_SECRET) phải được cấu hình` | Chưa có `backend/secrets.properties`, chưa điền `JWT_SECRET`, hoặc không chạy từ thư mục `backend` (Bước 3) |
| `Access denied for user 'eventqr_app'` | `DB_PASSWORD` khác mật khẩu đã tạo ở Bước 2 |
| `Communications link failure` | MySQL chưa chạy: mở `services.msc`, khởi động dịch vụ MySQL |
| `eventqr-dev.p12` không tìm thấy | Chưa làm Bước 4, hoặc không chạy từ thư mục `backend` |
| `Port 8443 was already in use` | Backend đang chạy ở cửa sổ khác, tắt cửa sổ đó |
| App báo không kết nối được, hoặc "Đã có lỗi xảy ra" khi đăng nhập | Backend chưa chạy, thiếu `https` trong `SPRING_PROFILES_ACTIVE`, hoặc vừa tạo lại chứng chỉ mà chưa chạy lại `flutter run` |
| Organizer không thấy sự kiện | ADMIN mở sửa sự kiện và chọn organizer đó |
| Không hủy được vé | Đã quá hạn hủy của sự kiện, mặc định 72 giờ |

### Khi kéo code mới về

```powershell
git pull
cd event_ticket_app
flutter pub get
```

Rồi chạy lại Bước 5 và Bước 6. **Máy đã có dữ liệu từ bản cũ**: làm thêm mục 2 trong [TRIEN_KHAI.md](TRIEN_KHAI.md), nếu không sự kiện và ảnh cũ sẽ không hiện.

### Chạy test

```powershell
cd backend; .\mvnw.cmd test              # không cần MySQL
cd ..\event_ticket_app; flutter test
```

---

## 📚 Tài Liệu Khác

- [TRIEN_KHAI.md](TRIEN_KHAI.md): nâng cấp DB cũ, production, build APK phát hành.
- [KE_HOACH_BAO_MAT.md](KE_HOACH_BAO_MAT.md): thiết kế bảo mật và lý do.
- [NGHIEM_THU_BAO_MAT.md](NGHIEM_THU_BAO_MAT.md): bằng chứng kiểm thử từng cơ chế.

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