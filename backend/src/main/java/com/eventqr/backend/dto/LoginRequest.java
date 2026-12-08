package com.eventqr.backend.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class LoginRequest {
    @NotBlank(message = "Vui lòng nhập email")
    @Email(message = "Email không đúng định dạng")
    @Size(max = 150, message = "Email không vượt quá 150 ký tự")
    private String email;

    /** Bỏ khoảng trắng đầu/cuối TRƯỚC khi kiểm tra @Email (bàn phím điện thoại hay thêm dấu cách cuối). */
    public void setEmail(String email) {
        this.email = email == null ? null : email.trim();
    }

    /**
     * Chỉ giới hạn độ dài để chặn body quá lớn – KHÔNG áp chính sách mật khẩu mới ở đây: tài khoản cũ có thể đang
     * dùng mật khẩu theo quy tắc cũ và vẫn phải đăng nhập được.
     */
    @NotBlank(message = "Vui lòng nhập mật khẩu")
    @Size(max = 1024, message = "Mật khẩu quá dài")
    private String password;
}
