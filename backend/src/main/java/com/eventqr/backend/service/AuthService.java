package com.eventqr.backend.service;

import com.eventqr.backend.dto.AuthResponse;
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
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;
    private final JwtUtil jwtUtil;
    private final AuditService audit;

    public Map<String, Object> register(RegisterRequest request) {
        if (userRepository.existsByEmail(request.getEmail())) {
            throw new AppException(ErrorCode.EMAIL_ALREADY_EXISTS);
        }
        PasswordPolicy.validateNew(request.getPassword());   // gồm giới hạn 72 byte UTF-8 của BCrypt

        User user = User.builder()
                .name(request.getName().trim())
                .email(request.getEmail())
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

    public AuthResponse login(LoginRequest request) {
        String email = request.getEmail();
        User checkUser = userRepository.findByEmail(email).orElse(null);
        if (checkUser == null) {
            audit.failure(AuditAction.LOGIN_FAILED, null, email, "USER", null, ErrorCode.INVALID_CREDENTIALS.name(), null);
            throw new AppException(ErrorCode.INVALID_CREDENTIALS);
        }
        if (Boolean.FALSE.equals(checkUser.getIsActive())) {
            audit.failure(AuditAction.LOGIN_LOCKED, checkUser, null, "USER", checkUser.getId(), ErrorCode.ACCOUNT_LOCKED.name(), null);
            throw new AppException(ErrorCode.ACCOUNT_LOCKED);
        }
        try {
            Authentication authentication = authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(email, request.getPassword()));
            CustomUserDetails userDetails = (CustomUserDetails) authentication.getPrincipal();
            User user = userDetails.getUser();
            audit.success(AuditAction.LOGIN_SUCCESS, user, "USER", user.getId(), null);
            return AuthResponse.builder()
                    .token(jwtUtil.generateToken(userDetails))
                    .role(user.getRole())
                    .userId(user.getId())
                    .name(user.getName())
                    .email(user.getEmail())
                    .build();
        } catch (AuthenticationException e) {
            audit.failure(AuditAction.LOGIN_FAILED, null, email, "USER", null, ErrorCode.INVALID_CREDENTIALS.name(), null);
            throw new AppException(ErrorCode.INVALID_CREDENTIALS);
        }
    }
}
