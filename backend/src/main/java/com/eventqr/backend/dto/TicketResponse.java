package com.eventqr.backend.dto;

import com.eventqr.backend.entity.Ticket;
import com.eventqr.backend.entity.Event;
import lombok.Builder;
import lombok.Data;
import java.time.LocalDateTime;

@Data
@Builder
public class TicketResponse {
    private Long ticketId;
    private String ticketCode;
    private String status;
    private Long eventId;
    private String eventTitle;
    private LocalDateTime startTime;
    private LocalDateTime endTime;
    private String location;
    private Integer cancelDeadlineHours;
    /** Chỉ trả cho CHỦ VÉ (mọi endpoint dùng DTO này đều đã kiểm tra chủ sở hữu); null → app hiển thị mã tĩnh. */
    private String qrSecret;

    public static TicketResponse from(Ticket ticket) {
        Event event = ticket.getBooking().getEvent();
        return TicketResponse.builder()
                .ticketId(ticket.getId())
                .ticketCode(ticket.getTicketCode())
                .status(ticket.getBooking().getStatus() == com.eventqr.backend.entity.enums.BookingStatus.CANCELLED ? "CANCELLED" : ticket.getStatus().name())
                .eventId(event.getId())
                .eventTitle(event.getTitle())
                .startTime(event.getStartTime())
                .endTime(event.getEndTime())
                .location(event.getLocation())
                .cancelDeadlineHours(event.getCancelDeadlineHours())
                .qrSecret(ticket.getBooking().getStatus() == com.eventqr.backend.entity.enums.BookingStatus.CANCELLED
                        ? null : ticket.getQrSecret())
                .build();
    }
}
