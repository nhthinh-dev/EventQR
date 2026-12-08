package com.eventqr.backend.dto;

import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class TicketVerifyResponse {
    private String ticketCode;
    private String attendeeName;
    private String attendeeEmail;
    private String attendeePhone;
    private java.time.LocalDate attendeeDob;
    private String eventTitle;
    private String status;

    /** Che số điện thoại khi soát vé (09****1234): đủ để đối chiếu, không lộ toàn bộ. */
    public static String maskPhone(String phone) {
        if (phone == null || phone.isBlank()) return phone;
        String p = phone.trim();
        if (p.length() <= 6) return "*".repeat(p.length());
        return p.substring(0, 2) + "*".repeat(p.length() - 6) + p.substring(p.length() - 4);
    }
}
