package com.eventqr.backend.dto;

import com.eventqr.backend.entity.AuditLog;
import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@Builder
public class AuditLogResponse {
    private Long id;
    private String action;
    private String result;
    private Long actorId;
    private String actorEmail;
    private String targetType;
    private Long targetId;
    private String errorCode;
    private String details;
    private String ip;
    private String userAgent;
    private LocalDateTime createdAt;

    public static AuditLogResponse from(AuditLog a) {
        return AuditLogResponse.builder()
                .id(a.getId())
                .action(a.getAction().name())
                .result(a.getResult())
                .actorId(a.getActorId())
                .actorEmail(a.getActorEmail())
                .targetType(a.getTargetType())
                .targetId(a.getTargetId())
                .errorCode(a.getErrorCode())
                .details(a.getDetails())
                .ip(a.getIp())
                .userAgent(a.getUserAgent())
                .createdAt(a.getCreatedAt())
                .build();
    }
}
