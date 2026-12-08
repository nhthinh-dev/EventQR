-- =====================================================================
--  EventQR – Phase 5 (QR động): thêm tickets.qr_secret (NULL = vé dùng mã tĩnh cho tới khi chạy migration B.3).
--  Idempotent. Chạy bằng tài khoản QUẢN TRỊ sau khi sao lưu + dừng backend:
--    mysql --protocol=TCP -h <host> -P <port> -u <admin_user> -p <db> -e "source backend/db/upgrade-phase5.sql"
--  Hủy vé từ Phase 5 là hủy MỀM (bookings.status = 'CANCELLED') – không cần đổi cột nào khác.
-- =====================================================================
SET @ddl = (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE tickets ADD COLUMN qr_secret VARCHAR(64) NULL',
    'DO 0')
  FROM information_schema.columns
  WHERE table_schema = DATABASE() AND table_name = 'tickets' AND column_name = 'qr_secret');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;
