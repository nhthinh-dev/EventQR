-- =====================================================================
--  EventQR – Phase 3 (JWT thu hồi được): thêm users.token_version.
--  Idempotent; tài khoản cũ nhận 0. Mọi token cũ đều thiếu claim "tv" nên mọi người phải đăng nhập lại một lần
--  (hành vi mong muốn). Chạy bằng tài khoản QUẢN TRỊ sau khi sao lưu + dừng backend:
--    mysql --protocol=TCP -h <host> -P <port> -u <admin_user> -p <db> -e "source backend/db/upgrade-phase3.sql"
-- =====================================================================
SET @ddl = (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE users ADD COLUMN token_version INT NOT NULL DEFAULT 0',
    'DO 0')
  FROM information_schema.columns
  WHERE table_schema = DATABASE() AND table_name = 'users' AND column_name = 'token_version');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;
