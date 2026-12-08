package com.eventqr.backend.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class CheckInRequest {
    @NotBlank(message = "Mã vé không được để trống")
    @Size(max = ValidationPatterns.TICKET_CODE_MAX, message = "Mã vé không hợp lệ")
    @Pattern(regexp = ValidationPatterns.TICKET_CODE, message = "Mã vé không hợp lệ")
    private String ticketCode;

    @NotNull(message = "ID sự kiện không được để trống")
    private Long eventId;
}
