-- =====================================================================
--  EventQR – lược đồ CSDL đầy đủ (khớp với các @Entity hiện tại).
--
--  Dùng cho:
--    * Khởi tạo DB mới cho profile "prod" (spring.jpa.hibernate.ddl-auto=validate
--      KHÔNG tự tạo bảng → phải chạy file này trước khi khởi động lần đầu).
--    * Đối chiếu khi review thay đổi entity: mỗi lần thêm/sửa cột trong entity
--      phải cập nhật file này (và script nâng cấp trong KE_HOACH_BAO_MAT.md, Phụ lục B).
--
--  Cột thời gian dùng DATETIME(6) (micro giây) – giống hệt bảng do Hibernate ddl-auto tạo,
--  và EventService kiểm tra end_time > start_time ở đúng độ chính xác này.
--
--  Script KHÔNG tự chọn database: chạy vào đúng database mà DB_URL trỏ tới, ví dụ
--    mysql --protocol=TCP -h <host> -P <port> -u <admin_user> -p -e "CREATE DATABASE IF NOT EXISTS <db> CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci"
--    mysql --protocol=TCP -h <host> -P <port> -u <admin_user> -p <db> -e "source backend/schema.sql"
--  (<admin_user> = tài khoản quản trị MySQL có quyền CREATE; chạy từ thư mục gốc repo)
-- =====================================================================

-- 1. Người dùng (USER / ORGANIZER / ADMIN)
CREATE TABLE IF NOT EXISTS users (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  name VARCHAR(100) NOT NULL,
  email VARCHAR(150) NOT NULL UNIQUE,
  password VARCHAR(255) NOT NULL,
  role ENUM('USER','ORGANIZER','ADMIN') NOT NULL DEFAULT 'USER',
  phone VARCHAR(20) NULL,
  dob DATE NULL,
  is_active BIT(1) NULL DEFAULT b'1',
  token_version INT NOT NULL DEFAULT 0,   -- Phase 3: claim "tv" của JWT; tăng ⇒ thu hồi mọi phiên
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6)
);

-- 2. Sự kiện
CREATE TABLE IF NOT EXISTS events (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  organizer_id BIGINT NOT NULL,
  title VARCHAR(200) NOT NULL,
  description TEXT,
  image_url VARCHAR(500),
  location VARCHAR(255) NOT NULL,
  start_time DATETIME(6) NOT NULL,
  end_time DATETIME(6) NOT NULL,
  capacity INT NOT NULL,
  cancel_deadline_hours INT NOT NULL DEFAULT 72,
  status ENUM('OPEN','CLOSED') NOT NULL DEFAULT 'OPEN',
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  CONSTRAINT fk_events_organizer FOREIGN KEY (organizer_id) REFERENCES users(id),
  CONSTRAINT chk_events_capacity CHECK (capacity > 0),
  CONSTRAINT chk_events_time CHECK (end_time > start_time)
);

-- 3. Đặt vé
CREATE TABLE IF NOT EXISTS bookings (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  user_id BIGINT NOT NULL,
  event_id BIGINT NOT NULL,
  booking_time DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  status ENUM('CONFIRMED','CANCELLED') NOT NULL DEFAULT 'CONFIRMED',
  CONSTRAINT fk_bookings_user FOREIGN KEY (user_id) REFERENCES users(id),
  CONSTRAINT fk_bookings_event FOREIGN KEY (event_id) REFERENCES events(id),
  CONSTRAINT uq_bookings_user_event UNIQUE (user_id, event_id)
);

-- 4. Vé định danh
CREATE TABLE IF NOT EXISTS tickets (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  booking_id BIGINT NOT NULL UNIQUE,
  ticket_code VARCHAR(50) NOT NULL UNIQUE,
  status ENUM('VALID','CHECKED_IN') NOT NULL DEFAULT 'VALID',
  qr_secret VARCHAR(64) NULL,
  version BIGINT NOT NULL DEFAULT 0,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  CONSTRAINT fk_tickets_booking FOREIGN KEY (booking_id) REFERENCES bookings(id)
);

-- 5. Lịch sử check-in
CREATE TABLE IF NOT EXISTS check_ins (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  ticket_id BIGINT NOT NULL UNIQUE,
  checked_in_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  checked_in_by BIGINT NOT NULL,
  photo_url VARCHAR(500) NULL,
  CONSTRAINT fk_checkins_ticket FOREIGN KEY (ticket_id) REFERENCES tickets(id),
  CONSTRAINT fk_checkins_by FOREIGN KEY (checked_in_by) REFERENCES users(id),
  INDEX idx_checkins_photo_url (photo_url)
);

-- 6. Nhật ký truy vết (Phase 2). action là VARCHAR (không phải ENUM) để thêm hành động mới không cần ALTER.
--    Không có khóa ngoại: log phải còn nguyên kể cả khi đối tượng liên quan bị xóa.
CREATE TABLE IF NOT EXISTS audit_logs (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  action VARCHAR(40) NOT NULL,
  result VARCHAR(10) NOT NULL,
  actor_id BIGINT NULL,
  actor_email VARCHAR(150) NULL,
  target_type VARCHAR(30) NULL,
  target_id BIGINT NULL,
  error_code VARCHAR(50) NULL,
  details VARCHAR(1000) NULL,
  ip VARCHAR(45) NULL,
  user_agent VARCHAR(255) NULL,
  created_at DATETIME(6) NOT NULL,
  INDEX idx_audit_action_time (action, created_at),
  INDEX idx_audit_actor (actor_id),
  INDEX idx_audit_target (target_type, target_id)
);

-- 7. Phân công organizer theo sự kiện (Phase 4): organizer chỉ thao tác sự kiện có dòng ở đây.
CREATE TABLE IF NOT EXISTS event_staff (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  event_id BIGINT NOT NULL,
  user_id BIGINT NOT NULL,
  CONSTRAINT uq_event_staff UNIQUE (event_id, user_id),
  CONSTRAINT fk_event_staff_event FOREIGN KEY (event_id) REFERENCES events(id),
  CONSTRAINT fk_event_staff_user  FOREIGN KEY (user_id)  REFERENCES users(id)
);

-- Đánh dấu các bước dữ liệu chỉ chạy một lần (script nâng cấp). Cài mới: không có dữ liệu cũ cần gán.
CREATE TABLE IF NOT EXISTS schema_migrations (
  id VARCHAR(100) PRIMARY KEY,
  applied_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6)
);
INSERT IGNORE INTO schema_migrations (id) VALUES ('phase4-event-staff-backfill');
