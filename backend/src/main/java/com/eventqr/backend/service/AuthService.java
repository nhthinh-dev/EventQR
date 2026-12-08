package com.eventqr.backend.service;

import com.eventqr.backend.dto.AuthResponse;
import com.eventqr.backend.dto.ChangePasswordRequest;
import com.eventqr.backend.dto.LoginRequest;
import com.eventqr.backend.dto.RegisterRequest;
import com.eventqr.backend.entity.User;
import com.eventqr.backend.entity.enums.AuditAction;
import com.eventqr.backend.entity.enums.Role;
import com.eventqr.backend.exception.AppException;
import com.eventqr.backend.exception.ErrorCode;
import com.eventqr.backend.repository.UserRepository;
import com.eventqr.backend.security.CustomUserDetails;
import com.eventqr.backend.security.JwtUtil;
import com.eventqr.backend.security.LoginAttemptService;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;
    private final JwtUtil jwtUtil;
    private final AuditService audit;
    private final LoginAttemptService attempts;

    /** Email so khớp không phân biệt hoa/thường + bỏ khoảng trắng (DB MySQL dùng collation không phân biệt hoa/thường). */
    public static String normalizeEmail(String email) {
        return email == null ? null : email.trim().toLowerCase(Locale.ROOT);
    }

    public Map<String, Object> register(RegisterRequest request) {
        String email = normalizeEmail(request.getEmail());
        if (userRepository.existsByEmail(email)) {
            throw new AppException(ErrorCode.EMAIL_ALREADY_EXISTS);
        }
        PasswordPolicy.validateNew(request.getPassword());   // gồm giới hạn 72 byte UTF-8 của BCrypt

        User user = User.builder()
                .name(request.getName().trim())
                .email(email)
                .password(passwordEncoder.encode(request.getPassword()))
                .role(Role.USER)                              // luôn tạo USER theo đặc tả
                .phone(request.getPhone())
                .dob(request.getDob())
                .build();
        try {
            userRepository.save(user);
        } catch (DataIntegrityViolationException e) {           // hai request đăng ký cùng email song song
            throw new AppException(ErrorCode.EMAIL_ALREADY_EXISTS);
        }
        audit.success(AuditAction.REGISTER, user, "USER", user.getId(), null);

        Map<String, Object> res = new HashMap<>();
        res.put("userId", user.getId());
        res.put("email", user.getEmail());
        res.put("message", "Đăng ký thành công");
        return res;
    }

    /**
     * Xác thực mật khẩu TRƯỚC, kiểm tra khóa SAU: email không tồn tại / sai mật khẩu / tài khoản khóa mà sai mật
     * khẩu đều cho cùng một kết quả (INVALID_CREDENTIALS) → không dò được email nào tồn tại. Mỗi lần thử phải đặt
     * chỗ ở LoginAttemptService trước khi chạy BCrypt.
     */
    public AuthResponse login(LoginRequest req) {
        String email = normalizeEmail(req.getEmail());
        LoginAttemptService.Reservation slot = attempts.tryAcquire(email, currentIp()).orElse(null);
        if (slot == null) {
            audit.failure(AuditAction.LOGIN_RATE_LIMITED, null, email, "USER", null, ErrorCode.TOO_MANY_ATTEMPTS.name(), null);
            throw new AppException(ErrorCode.TOO_MANY_ATTEMPTS);
        }
        boolean succeeded = false;
        try {
            Authentication auth = authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(email, req.getPassword()));
            CustomUserDetails principal = (CustomUserDetails) auth.getPrincipal();
            User user = principal.getUser();
            if (Boolean.FALSE.equals(user.getIsActive())) {
                audit.failure(AuditAction.LOGIN_LOCKED, user, null, "USER", user.getId(), ErrorCode.ACCOUNT_LOCKED.name(), null);
                throw new AppException(ErrorCode.ACCOUNT_LOCKED);
            }
            attempts.onSuccess(slot);
            succeeded = true;
            audit.success(AuditAction.LOGIN_SUCCESS, user, "USER", user.getId(), null);
            return AuthResponse.builder()
                    .token(jwtUtil.generateToken(principal))
                    .role(user.getRole())
                    .userId(user.getId())
                    .name(user.getName())
                    .email(user.getEmail())
                    .build();
        } catch (AuthenticationException e) {
            audit.failure(AuditAction.LOGIN_FAILED, null, email, "USER", null, ErrorCode.INVALID_CREDENTIALS.name(), null);
            throw new AppException(ErrorCode.INVALID_CREDENTIALS);
        } finally {
            if (!succeeded) attempts.onFailure(slot);           // mọi đường không thành công đều tính một lần sai
        }
    }

    /** Thu hồi MỌI token của tài khoản (mọi thiết bị) – an toàn và chấp nhận được với ứng dụng soát vé. */
    @Transactional
    public void logout(User me) {
        userRepository.bumpTokenVersion(me.getId());
        audit.success(AuditAction.LOGOUT, me, "USER", me.getId(), null);
    }

    /**
     * Đổi mật khẩu trong MỘT giao dịch: kiểm tra mật khẩu hiện tại (có giới hạn số lần như đăng nhập), đổi CÓ ĐIỀU
     * KIỆN theo hash vừa xác thực (hai request song song không thể cùng thành công), thu hồi mọi phiên cũ và trả
     * token mới để app giữ phiên hiện tại.
     */
    @Transactional
    public Map<String, String> changePassword(User me, ChangePasswordRequest req) {
        LoginAttemptService.Reservation slot = attempts.tryAcquire(normalizeEmail(me.getEmail()), currentIp()).orElse(null);
        if (slot == null) {
            audit.failure(AuditAction.PASSWORD_CHANGED, me, null, "USER", me.getId(), ErrorCode.TOO_MANY_ATTEMPTS.name(), null);
            throw new AppException(ErrorCode.TOO_MANY_ATTEMPTS);
        }
        boolean succeeded = false;
        try {
            User u = userRepository.findById(me.getId()).orElseThrow(() -> new AppException(ErrorCode.UNAUTHORIZED));
            String verifiedHash = u.getPassword();
            if (!passwordEncoder.matches(req.getCurrentPassword(), verifiedHash)) {
                throw new AppException(ErrorCode.WRONG_PASSWORD);
            }
            attempts.onSuccess(slot);
            succeeded = true;
            PasswordPolicy.validateNew(req.getNewPassword());
            if (passwordEncoder.matches(req.getNewPassword(), verifiedHash)) {
                throw new AppException(ErrorCode.WEAK_PASSWORD);   // trùng mật khẩu cũ: không phải "đổi"
            }
            if (userRepository.replacePasswordIfUnchanged(u.getId(), verifiedHash,
                    passwordEncoder.encode(req.getNewPassword())) == 0) {
                throw new AppException(ErrorCode.WRONG_PASSWORD);
            }
            userRepository.bumpTokenVersion(u.getId());          // cùng giao dịch: thu hồi mọi phiên cũ
            User fresh = userRepository.findById(u.getId()).orElseThrow();
            audit.success(AuditAction.PASSWORD_CHANGED, fresh, "USER", fresh.getId(), null);
            return Map.of("token", jwtUtil.generateToken(new CustomUserDetails(fresh)));
        } catch (AppException e) {
            audit.failure(AuditAction.PASSWORD_CHANGED, me, null, "USER", me.getId(), e.getErrorCode().name(), null);
            throw e;
        } finally {
            if (!succeeded) attempts.onFailure(slot);
        }
    }

    private static String currentIp() {
        return RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes sra
                ? sra.getRequest().getRemoteAddr() : "unknown";
    }
}
