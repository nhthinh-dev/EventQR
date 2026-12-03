-- =====================================================================
--  EventQR – nâng cấp TẠI CHỖ một database tạo từ schema.sql bản cũ
--  (commit đầu tiên) lên lược đồ hiện tại, KHÔNG mất dữ liệu.
--
--  Bản cũ thiếu: users.phone, users.dob, users.is_active,
--                events.cancel_deadline_hours.
--
--  * Idempotent: chạy lại nhiều lần không lỗi (cột đã có thì bỏ qua).
--  * Không cần DELIMITER / stored procedure → chạy được bằng mysql CLI,
--    MySQL Workbench hoặc DBeaver.
--  * SAO LƯU TRƯỚC:  mysqldump -h <host> -u <user> -p <db> > backup.sql
--  * Chạy vào đúng database mà DB_URL trỏ tới:
--      mysql -h <host> -P <port> -u <user> -p <db> < backend/db/upgrade-legacy-schema.sql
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
UPDATE users SET is_active = b'1' WHERE is_active IS NULL;

-- events.cancel_deadline_hours (sự kiện cũ nhận hạn hủy mặc định 72 giờ)
SET @ddl = (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE events ADD COLUMN cancel_deadline_hours INT NOT NULL DEFAULT 72 AFTER capacity',
    'DO 0')
  FROM information_schema.columns
  WHERE table_schema = DATABASE() AND table_name = 'events' AND column_name = 'cancel_deadline_hours');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;
