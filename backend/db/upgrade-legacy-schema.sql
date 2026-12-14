-- =====================================================================
--  EventQR – nâng cấp TẠI CHỖ một database tạo từ schema.sql bản cũ
--  (commit đầu tiên) lên lược đồ hiện tại, KHÔNG mất dữ liệu.
--
--  Bản cũ thiếu: users.phone, users.dob, users.is_active,
--                events.cancel_deadline_hours;
--  và dùng DATETIME (giây) thay vì DATETIME(6) (micro giây) như lược đồ hiện tại
--  / bảng do Hibernate ddl-auto tạo → đổi sang DATETIME(6), giữ nguyên dữ liệu.
--
--  * Idempotent: chạy lại nhiều lần không lỗi (cột đã có thì bỏ qua).
--  * Không cần DELIMITER / stored procedure → chạy được bằng mysql CLI,
--    MySQL Workbench hoặc DBeaver.
--  * Dùng tài khoản QUẢN TRỊ MySQL (<admin_user>): cần ALTER, và mysqldump (8.0.21+) cần PROCESS.
--  * SAO LƯU TRƯỚC, ra NGOÀI thư mục repo (dump chứa dữ liệu cá nhân + hash mật khẩu), và chỉ nâng cấp
--    khi sao lưu thành công (xem TRIEN_KHAI.md – có bản bash và PowerShell):
--      mysqldump --protocol=TCP -h <host> -P <port> -u <admin_user> -p --single-transaction --no-tablespaces
--                --result-file="$BK" <db> && test -s "$BK" && <lệnh dưới>
--    với BK="$(mktemp "$HOME/eventqr-backup-$(date +%Y%m%d-%H%M%S)-XXXXXX")" (file mới mỗi lần, quyền 600).
--  * Chạy được cả khi bật Safe Updates (MySQL Workbench): script không có UPDATE/DELETE.
--  * Mọi lệnh chạy từ thư mục gốc repo.
--  * Chạy vào đúng database mà DB_URL trỏ tới:
--      mysql --protocol=TCP -h <host> -P <port> -u <admin_user> -p <db> -e "source backend/db/upgrade-legacy-schema.sql"
-- =====================================================================

-- users.phone
SET @ddl = (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE users ADD COLUMN phone VARCHAR(20) NULL',
    'DO 0')
  FROM information_schema.columns
  WHERE table_schema = DATABASE() AND table_name = 'users' AND column_name = 'phone');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- users.dob
SET @ddl = (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE users ADD COLUMN dob DATE NULL',
    'DO 0')
  FROM information_schema.columns
  WHERE table_schema = DATABASE() AND table_name = 'users' AND column_name = 'dob');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- users.is_active (tài khoản cũ mặc định đang hoạt động)
SET @ddl = (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE users ADD COLUMN is_active BIT(1) NULL DEFAULT b''1''',
    'DO 0')
  FROM information_schema.columns
  WHERE table_schema = DATABASE() AND table_name = 'users' AND column_name = 'is_active');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;
-- Không cần UPDATE bù: ADD COLUMN ... DEFAULT b'1' tự điền 1 cho các dòng sẵn có, còn NULL (nếu cột do
-- Hibernate tạo trước đó) vẫn được app coi là "đang hoạt động". Bỏ UPDATE để script chạy được cả khi
-- MySQL Workbench bật Safe Updates (UPDATE không lọc theo khóa sẽ bị từ chối giữa chừng).

-- events.cancel_deadline_hours (sự kiện cũ nhận hạn hủy mặc định 72 giờ)
SET @ddl = (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE events ADD COLUMN cancel_deadline_hours INT NOT NULL DEFAULT 72 AFTER capacity',
    'DO 0')
  FROM information_schema.columns
  WHERE table_schema = DATABASE() AND table_name = 'events' AND column_name = 'cancel_deadline_hours');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- Cột thời gian: DATETIME (giây) → DATETIME(6) (micro giây); cột đã là DATETIME(6) thì bỏ qua.
SET @ddl = (SELECT IF(COUNT(*) = 1,
    'ALTER TABLE users MODIFY COLUMN created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6)',
    'DO 0')
  FROM information_schema.columns
  WHERE table_schema = DATABASE() AND table_name = 'users' AND column_name = 'created_at'
    AND data_type = 'datetime' AND datetime_precision = 0);
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;
SET @ddl = (SELECT IF(COUNT(*) = 1,
    'ALTER TABLE events MODIFY COLUMN start_time DATETIME(6) NOT NULL',
    'DO 0')
  FROM information_schema.columns
  WHERE table_schema = DATABASE() AND table_name = 'events' AND column_name = 'start_time'
    AND data_type = 'datetime' AND datetime_precision = 0);
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;
SET @ddl = (SELECT IF(COUNT(*) = 1,
    'ALTER TABLE events MODIFY COLUMN end_time DATETIME(6) NOT NULL',
    'DO 0')
  FROM information_schema.columns
  WHERE table_schema = DATABASE() AND table_name = 'events' AND column_name = 'end_time'
    AND data_type = 'datetime' AND datetime_precision = 0);
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;
SET @ddl = (SELECT IF(COUNT(*) = 1,
    'ALTER TABLE events MODIFY COLUMN created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6)',
    'DO 0')
  FROM information_schema.columns
  WHERE table_schema = DATABASE() AND table_name = 'events' AND column_name = 'created_at'
    AND data_type = 'datetime' AND datetime_precision = 0);
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;
SET @ddl = (SELECT IF(COUNT(*) = 1,
    'ALTER TABLE bookings MODIFY COLUMN booking_time DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6)',
    'DO 0')
  FROM information_schema.columns
  WHERE table_schema = DATABASE() AND table_name = 'bookings' AND column_name = 'booking_time'
    AND data_type = 'datetime' AND datetime_precision = 0);
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;
SET @ddl = (SELECT IF(COUNT(*) = 1,
    'ALTER TABLE tickets MODIFY COLUMN created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6)',
    'DO 0')
  FROM information_schema.columns
  WHERE table_schema = DATABASE() AND table_name = 'tickets' AND column_name = 'created_at'
    AND data_type = 'datetime' AND datetime_precision = 0);
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;
SET @ddl = (SELECT IF(COUNT(*) = 1,
    'ALTER TABLE check_ins MODIFY COLUMN checked_in_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6)',
    'DO 0')
  FROM information_schema.columns
  WHERE table_schema = DATABASE() AND table_name = 'check_ins' AND column_name = 'checked_in_at'
    AND data_type = 'datetime' AND datetime_precision = 0);
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;
