package com.eventqr.backend.security;

import com.eventqr.backend.entity.User;
import com.eventqr.backend.entity.enums.AuditAction;
import com.eventqr.backend.exception.ErrorCode;
import com.eventqr.backend.service.AuditService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.stereotype.Component;

import java.io.IOException;

/** 403 theo định dạng lỗi chung + ghi ACCESS_DENIED (giúp phát hiện dò quyền / IDOR). */
@Component
@RequiredArgsConstructor
public class JwtAccessDeniedHandler implements AccessDeniedHandler {
    private final AuditService audit;

    @Override
    public void handle(HttpServletRequest request, HttpServletResponse response, AccessDeniedException ex) throws IOException {
        auditDenied(audit, request.getMethod() + " " + request.getRequestURI());
        response.setContentType("application/json;charset=UTF-8");
        response.setStatus(HttpServletResponse.SC_FORBIDDEN);
        response.getWriter().write("{\"success\":false,\"errorCode\":\"FORBIDDEN\",\"message\":\""
                + ErrorCode.FORBIDDEN.getMessage() + "\"}");
    }

    /** Dùng chung cho handler này và GlobalExceptionHandler (từ chối ở tầng @PreAuthorize). */
    public static void auditDenied(AuditService audit, String details) {
        Authentication a = SecurityContextHolder.getContext().getAuthentication();
        User actor = a != null && a.getPrincipal() instanceof CustomUserDetails d ? d.getUser() : null;
        audit.failure(AuditAction.ACCESS_DENIED, actor, null, "HTTP", null, ErrorCode.FORBIDDEN.name(), details);
    }
}
