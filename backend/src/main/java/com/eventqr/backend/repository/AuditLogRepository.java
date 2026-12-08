package com.eventqr.backend.repository;

import com.eventqr.backend.entity.AuditLog;
import com.eventqr.backend.entity.enums.AuditAction;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface AuditLogRepository extends JpaRepository<AuditLog, Long> {
    Page<AuditLog> findAllByOrderByCreatedAtDescIdDesc(Pageable pageable);

    Page<AuditLog> findByActionOrderByCreatedAtDescIdDesc(AuditAction action, Pageable pageable);

    List<AuditLog> findByActionAndActorEmail(AuditAction action, String actorEmail);

    List<AuditLog> findByActionAndTargetTypeAndTargetId(AuditAction action, String targetType, Long targetId);
}
