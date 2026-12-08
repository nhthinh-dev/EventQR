package com.eventqr.backend.controller;
import com.eventqr.backend.dto.ChangePasswordRequest;
import com.eventqr.backend.dto.ProfileUpdateRequest;
import com.eventqr.backend.dto.UserProfileResponse;
import com.eventqr.backend.security.CustomUserDetails;
import com.eventqr.backend.service.AuthService;
import com.eventqr.backend.service.UserService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/users")
@RequiredArgsConstructor
public class UserController {

    private final UserService userService;
    private final AuthService authService;

    @GetMapping("/me")
    public ResponseEntity<UserProfileResponse> getMyProfile(@AuthenticationPrincipal CustomUserDetails userDetails) {
        return ResponseEntity.ok(userService.getMyProfile(userDetails.getUser().getId()));
    }

    @PutMapping("/me")
    public ResponseEntity<UserProfileResponse> updateMyProfile(
            @AuthenticationPrincipal CustomUserDetails userDetails,
            @Valid @RequestBody ProfileUpdateRequest request) {
        return ResponseEntity.ok(userService.updateMyProfile(userDetails.getUser().getId(), request));
    }

    /** Đổi mật khẩu: {currentPassword, newPassword} → {token} mới (mọi phiên cũ bị thu hồi). */
    @PutMapping("/me/password")
    public ResponseEntity<Map<String, String>> changePassword(
            @AuthenticationPrincipal CustomUserDetails userDetails,
            @Valid @RequestBody ChangePasswordRequest request) {
        return ResponseEntity.ok(authService.changePassword(userDetails.getUser(), request));
    }
}
