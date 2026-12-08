package com.eventqr.backend.dto;

import com.eventqr.backend.service.PasswordPolicy;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Past;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class RegisterRequest {
    @NotBlank(message = "Tên không được để trống")
    @Size(max = 100, message = "Tên không vượt quá 100 ký tự")
    private String name;

    @NotBlank(message = "Email không được để trống")
    @Email(message = "Email không đúng định dạng")
    @Size(max = 150, message = "Email không vượt quá 150 ký tự")
    private String email;

    /** Bỏ khoảng trắng đầu/cuối TRƯỚC khi kiểm tra @Email (bàn phím điện thoại hay thêm dấu cách cuối). */
    public void setEmail(String email) {
        this.email = email == null ? null : email.trim();
    }

    @NotBlank(message = "Mật khẩu không được để trống")
    @Pattern(regexp = PasswordPolicy.REGEX, message = PasswordPolicy.MESSAGE)
    private String password;

    @Pattern(regexp = ValidationPatterns.PHONE, message = ValidationPatterns.PHONE_MESSAGE)
    private String phone;

    @Past(message = "Ngày sinh phải ở trong quá khứ")
    private java.time.LocalDate dob;
}
