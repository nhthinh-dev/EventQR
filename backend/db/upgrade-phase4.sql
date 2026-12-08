-- =====================================================================
--  EventQR – Phase 4 (RBAC / chống IDOR): bảng phân công event_staff + gán dữ liệu cũ (CHỈ LẦN ĐẦU).
--  Idempotent. Chạy bằng tài khoản QUẢN TRỊ sau khi sao lưu + dừng backend, TRƯỚC khi khởi động bản Phase 4:
--    mysql --protocol=TCP -h <host> -P <port> -u <admin_user> -p <db> -e "source backend/db/upgrade-phase4.sql"
--  Sau đó chạy script chuyển ảnh cũ (KE_HOACH_BAO_MAT.md, Phụ lục B.2) – bản Phase 4 không phục vụ gốc /uploads/.
-- =====================================================================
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

-- Giữ hành vi cũ: mọi organizer hiện có được gán vào mọi sự kiện hiện có – CHỈ LẦN ĐẦU. Chạy lại script sau khi
-- admin đã gỡ organizer khỏi sự kiện sẽ KHÔNG gán lại (giữ quyết định thu hồi quyền).
START TRANSACTION;
INSERT IGNORE INTO event_staff (event_id, user_id)
SELECT e.id, u.id FROM events e CROSS JOIN users u
WHERE u.role = 'ORGANIZER'
  AND NOT EXISTS (SELECT 1 FROM schema_migrations m WHERE m.id = 'phase4-event-staff-backfill');
INSERT IGNORE INTO schema_migrations (id) VALUES ('phase4-event-staff-backfill');
COMMIT;

-- Tra ảnh check-in theo URL (GET /api/files/checkins/<file>) dùng chỉ mục thay vì quét cả bảng
SET @ddl = (SELECT IF(COUNT(*) = 0,
    'CREATE INDEX idx_checkins_photo_url ON check_ins (photo_url)',
    'DO 0')
  FROM information_schema.statistics
  WHERE table_schema = DATABASE() AND table_name = 'check_ins' AND index_name = 'idx_checkins_photo_url');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;
