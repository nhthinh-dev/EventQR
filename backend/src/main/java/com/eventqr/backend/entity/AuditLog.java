package com.eventqr.backend.entity;

import com.eventqr.backend.entity.enums.AuditAction;
import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

/** Nhật ký truy vết. Không bao giờ chứa mật khẩu, JWT, qr_secret hay chữ ký QR. */
@Entity
@Table(name = "audit_logs", indexes = {
        @Index(name = "idx_audit_action_time", columnList = "action, created_at"),
        @Index(name = "idx_audit_actor", columnList = "actor_id"),
        @Index(name = "idx_audit_target", columnList = "target_type, target_id")
})
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class AuditLog {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    /** varchar thay vì ENUM của MySQL: thêm hành động mới không phải ALTER bảng. */
    @Enumerated(EnumType.STRING) @Column(nullable = false, columnDefinition = "varchar(40)")
    private AuditAction action;
    /** SUCCESS | FAILURE */
    @Column(nullable = false, length = 10)
    private String result;
    @Column(name = "actor_id")
    private Long actorId;
    @Column(name = "actor_email", length = 150)
    private String actorEmail;
    /** USER | EVENT | TICKET | FILE | HTTP */
    @Column(name = "target_type", length = 30)
    private String targetType;
    @Column(name = "target_id")
    private Long targetId;
    @Column(name = "error_code", length = 50)
    private String errorCode;
    @Column(length = 1000)
    private String details;
    @Column(length = 45)
    private String ip;
    @Column(name = "user_agent", length = 255)
    private String userAgent;
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @PrePersist
    void onCreate() {
        if (createdAt == null) createdAt = LocalDateTime.now();
    }
}
