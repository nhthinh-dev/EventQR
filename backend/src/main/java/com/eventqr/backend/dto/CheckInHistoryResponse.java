package com.eventqr.backend.dto;

import com.eventqr.backend.entity.CheckIn;
import com.eventqr.backend.entity.User;
import lombok.Builder;
import lombok.Data;
import java.time.LocalDateTime;

@Data
@Builder
public class CheckInHistoryResponse {
    private Long checkInId;
    private String ticketCode;
    private String attendeeName;
    private String attendeeEmail;
    private String attendeePhone;
    private java.time.LocalDate attendeeDob;
    private String eventTitle;
    private LocalDateTime checkedInAt;
    private String photoUrl;
    private CheckedInByDto checkedInBy;

    @Data
    @Builder
    public static class CheckedInByDto {
        private Long id;
        private String name;
        private String email;
    }

    /** Bản đầy đủ (ADMIN): gồm số điện thoại, ngày sinh và người soát vé. */
    public static CheckInHistoryResponse from(CheckIn ci) {
        User attendee = ci.getTicket().getBooking().getUser();
        User by = ci.getCheckedInBy();
        return CheckInHistoryResponse.builder()
                .checkInId(ci.getId())
                .ticketCode(ci.getTicket().getTicketCode())
                .attendeeName(attendee.getName())
                .attendeeEmail(attendee.getEmail())
                .attendeePhone(attendee.getPhone())
                .attendeeDob(attendee.getDob())
                .eventTitle(ci.getTicket().getBooking().getEvent().getTitle())
                .checkedInAt(ci.getCheckedInAt())
                .photoUrl(ci.getPhotoUrl())
                .checkedInBy(CheckedInByDto.builder().id(by.getId()).name(by.getName()).email(by.getEmail()).build())
                .build();
    }

    /** Bản rút gọn cho ORGANIZER (giữ đúng các field cũ: không số điện thoại / ngày sinh / người soát). */
    public static CheckInHistoryResponse brief(CheckIn ci) {
        User attendee = ci.getTicket().getBooking().getUser();
        return CheckInHistoryResponse.builder()
                .checkInId(ci.getId())
                .ticketCode(ci.getTicket().getTicketCode())
                .attendeeName(attendee.getName())
                .attendeeEmail(attendee.getEmail())
                .eventTitle(ci.getTicket().getBooking().getEvent().getTitle())
                .checkedInAt(ci.getCheckedInAt())
                .photoUrl(ci.getPhotoUrl())
                .build();
    }
}
