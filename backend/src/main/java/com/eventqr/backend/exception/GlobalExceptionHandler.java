package com.eventqr.backend.exception;

import com.eventqr.backend.security.JwtAccessDeniedHandler;
import com.eventqr.backend.service.AuditService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.web.firewall.RequestRejectedException;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;

/**
 * Mọi lỗi đều trả về cùng định dạng {success, errorCode, message, timestamp}. Lỗi đầu vào → 400 (không còn 500),
 * lỗi không lường trước → 500 với thông báo chung (chi tiết chỉ nằm trong log, không lộ ra client).
 */
@Slf4j
@RestControllerAdvice
@RequiredArgsConstructor
public class GlobalExceptionHandler {

    private final AuditService audit;

    static ResponseEntity<Map<String, Object>> body(HttpStatusCode status, String code, String message) {
        Map<String, Object> b = new HashMap<>();
        b.put("success", false);
        b.put("errorCode", code);
        b.put("message", message);
        b.put("timestamp", LocalDateTime.now().toString());
        return new ResponseEntity<>(b, status);
    }

    private static ResponseEntity<Map<String, Object>> body(ErrorCode c) {
        return body(c.getStatus(), c.name(), c.getMessage());
    }

    @ExceptionHandler(AppException.class)
    public ResponseEntity<Map<String, Object>> handleApp(AppException ex) {
        ErrorCode c = ex.getErrorCode();
        return body(c.getStatus(), c.name(), ex.getMessage());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Map<String, Object>> handleValidation(MethodArgumentNotValidException ex) {
        String msg = ex.getBindingResult().getFieldErrors().stream()
                .map(FieldError::getDefaultMessage).findFirst()
                .orElse(ErrorCode.VALIDATION_ERROR.getMessage());
        return body(HttpStatus.BAD_REQUEST, ErrorCode.VALIDATION_ERROR.name(), msg);
    }

    @ExceptionHandler({ConstraintViolationException.class, HandlerMethodValidationException.class,
            MethodArgumentTypeMismatchException.class, MissingServletRequestParameterException.class,
            MissingServletRequestPartException.class, HttpMessageNotReadableException.class,
            HttpMediaTypeNotSupportedException.class, IllegalArgumentException.class,
            RequestRejectedException.class})
    public ResponseEntity<Map<String, Object>> handleBadRequest(Exception ex) {
        log.debug("Bad request: {}", ex.getMessage());
        return body(ErrorCode.VALIDATION_ERROR);
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<Map<String, Object>> handleTooLarge(MaxUploadSizeExceededException ex) {
        return body(ErrorCode.FILE_TOO_LARGE);
    }

    /** Multipart hỏng / không phải multipart khi endpoint yêu cầu → lỗi đầu vào, không phải lỗi server. */
    @ExceptionHandler(MultipartException.class)
    public ResponseEntity<Map<String, Object>> handleMultipart(MultipartException ex) {
        return body(ErrorCode.VALIDATION_ERROR);
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<Map<String, Object>> handleMethod(HttpRequestMethodNotSupportedException ex) {
        return body(ErrorCode.METHOD_NOT_ALLOWED);
    }

    /** Tệp tĩnh không tồn tại (vd. /uploads/events/khong-co.jpg) → 404 thay vì 500. */
    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<Map<String, Object>> handleNoResource(NoResourceFoundException ex) {
        return body(ErrorCode.FILE_NOT_FOUND);
    }

    /**
     * BẮT BUỘC khi dùng @PreAuthorize: AccessDeniedException ném từ method security không đi qua
     * ExceptionTranslationFilter mà rơi vào đây – nếu không có handler này nó thành 500.
     */
    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<Map<String, Object>> handleDenied(AccessDeniedException ex, HttpServletRequest req) {
        JwtAccessDeniedHandler.auditDenied(audit, req.getMethod() + " " + req.getRequestURI());
        return body(ErrorCode.FORBIDDEN);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<Map<String, Object>> handleGeneral(Exception ex) {
        log.error("Unhandled exception", ex);
        return body(ErrorCode.INTERNAL_ERROR);
    }
}
