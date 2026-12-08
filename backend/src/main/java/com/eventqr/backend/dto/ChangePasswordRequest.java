package com.eventqr.backend.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class ChangePasswordRequest {
    @NotBlank(message = "Vui lòng nhập mật khẩu hiện tại")
    @Size(max = 1024, message = "Mật khẩu quá dài")
    private String currentPassword;

    /** Chính sách đầy đủ (gồm giới hạn 72 byte của BCrypt) kiểm tra ở PasswordPolicy.validateNew → WEAK_PASSWORD. */
    @NotBlank(message = "Vui lòng nhập mật khẩu mới")
    @Size(max = 1024, message = "Mật khẩu quá dài")
    private String newPassword;
}
