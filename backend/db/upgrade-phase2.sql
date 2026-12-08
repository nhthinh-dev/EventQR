-- =====================================================================
--  EventQR – Phase 2 (Audit log): thêm bảng audit_logs.
--  Idempotent, chỉ THÊM bảng, không đụng dữ liệu cũ. Chạy bằng tài khoản QUẢN TRỊ (prod: app không có quyền DDL),
--  sau khi đã sao lưu và dừng backend (xem KE_HOACH_BAO_MAT.md – Phụ lục B):
--    mysql --protocol=TCP -h <host> -P <port> -u <admin_user> -p <db> -e "source backend/db/upgrade-phase2.sql"
-- =====================================================================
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
