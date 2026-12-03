package com.eventqr.backend.dto;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class CheckInRequest {
    @NotBlank(message = "Mã vé không được để trống")
    private String ticketCode;
    @NotNull(message = "ID sự kiện không được để trống")
    private Long eventId;
}
