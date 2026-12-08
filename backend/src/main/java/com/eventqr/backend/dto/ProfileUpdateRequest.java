package com.eventqr.backend.dto;

import jakarta.validation.constraints.Past;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;
import java.time.LocalDate;

@Data
public class ProfileUpdateRequest {
    @Size(max = 100, message = "Tên không vượt quá 100 ký tự")
    private String name;

    @Pattern(regexp = ValidationPatterns.PHONE, message = ValidationPatterns.PHONE_MESSAGE)
    private String phone;

    @Past(message = "Ngày sinh phải ở trong quá khứ")
    private LocalDate dob;
}
