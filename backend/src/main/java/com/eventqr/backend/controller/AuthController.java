package com.eventqr.backend.controller;

import com.eventqr.backend.dto.AuthResponse;
import com.eventqr.backend.dto.LoginRequest;
import com.eventqr.backend.dto.RegisterRequest;
import com.eventqr.backend.security.CustomUserDetails;
import com.eventqr.backend.service.AuthService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;

    @PostMapping("/register")
    public ResponseEntity<Map<String, Object>> register(@Valid @RequestBody RegisterRequest request) {
        return new ResponseEntity<>(authService.register(request), HttpStatus.CREATED);
    }

    @PostMapping("/login")
    public ResponseEntity<AuthResponse> login(@Valid @RequestBody LoginRequest request) {
        return ResponseEntity.ok(authService.login(request));
    }

    /** Thu hồi mọi token của tài khoản (tăng token_version). Cần token hợp lệ: không có → 401. */
    @PostMapping("/logout")
    public ResponseEntity<Void> logout(@AuthenticationPrincipal CustomUserDetails me) {
        authService.logout(me.getUser());
        return ResponseEntity.noContent().build();
    }
}
