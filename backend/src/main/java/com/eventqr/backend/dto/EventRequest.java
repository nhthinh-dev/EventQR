package com.eventqr.backend.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;
import java.time.LocalDateTime;

@Data
public class EventRequest {
    @NotBlank(message = "Tên sự kiện không được để trống")
    @Size(max = 200, message = "Tên sự kiện không vượt quá 200 ký tự")
    private String title;

    @Size(max = 5000, message = "Mô tả không vượt quá 5000 ký tự")
    private String description;

    /** Chỉ ảnh đã upload lên server (/uploads/...) hoặc ảnh https bên ngoài; không javascript:, không http://. */
    @Size(max = 500, message = "Đường dẫn ảnh quá dài")
    @Pattern(regexp = "^$|^/uploads/[A-Za-z0-9._/-]+$|^https://\\S+$", message = "Đường dẫn ảnh không hợp lệ")
    private String imageUrl;

    @NotBlank(message = "Địa điểm không được để trống")
    @Size(max = 255, message = "Địa điểm không vượt quá 255 ký tự")
    private String location;

    @NotNull(message = "Thời gian bắt đầu không được để trống")
    private LocalDateTime startTime;

    @NotNull(message = "Thời gian kết thúc không được để trống")
    private LocalDateTime endTime;

    @NotNull(message = "Sức chứa không được để trống")
    @Min(value = 1, message = "Sức chứa phải lớn hơn 0")
    @Max(value = 100_000, message = "Sức chứa tối đa 100000")
    private Integer capacity;

    @Min(value = 0, message = "Hạn hủy vé không hợp lệ")
    @Max(value = 720, message = "Hạn hủy vé tối đa 720 giờ")
    private Integer cancelDeadlineHours;

    @Pattern(regexp = "(?i)OPEN|CLOSED", message = "Trạng thái sự kiện không hợp lệ")
    private String status;

    /**
     * Organizer được giao (tùy chọn). Tạo: null → gán mọi ORGANIZER đang hoạt động (hành vi cũ). Sửa: null → giữ
     * nguyên, [] → thu hồi toàn bộ, có giá trị → thay toàn bộ danh sách.
     */
    @Size(max = 500, message = "Danh sách người phụ trách quá dài")
    private java.util.List<@jakarta.validation.constraints.NotNull(message = "Id người phụ trách không hợp lệ") Long> staffIds;
}
