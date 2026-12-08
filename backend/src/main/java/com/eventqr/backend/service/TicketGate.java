package com.eventqr.backend.service;

import com.eventqr.backend.entity.Event;
import com.eventqr.backend.entity.Ticket;
import com.eventqr.backend.entity.User;
import com.eventqr.backend.entity.enums.BookingStatus;
import com.eventqr.backend.entity.enums.TicketStatus;
import com.eventqr.backend.exception.AppException;
import com.eventqr.backend.exception.ErrorCode;
import com.eventqr.backend.repository.TicketRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;

/** MỘT chỗ duy nhất quyết định vé có được vào cửa không (dùng chung cho soát vé và 2 kiểu check-in). */
@Service
public class TicketGate {
    private final TicketRepository ticketRepository;
    private final QrTokenService qr;
    private final EventAccessService access;
    private final long openBeforeHours;
    private final long closeAfterHours;

    public TicketGate(TicketRepository ticketRepository, QrTokenService qr, EventAccessService access,
                      @Value("${app.checkin.open-before-hours:4}") long openBeforeHours,
                      @Value("${app.checkin.close-after-hours:0}") long closeAfterHours) {
        this.ticketRepository = ticketRepository;
        this.qr = qr;
        this.access = access;
        this.openBeforeHours = openBeforeHours;
        this.closeAfterHours = closeAfterHours;
    }

    public record Admitted(Ticket ticket, boolean manual) {}

    public Admitted inspect(String raw, Long eventId, User operator) {
        access.assertCanOperate(eventId, operator);                         // IDOR
        QrTokenService.Parsed p = qr.parse(raw);
        // Chỉ tra TRONG sự kiện đã được phép: vé sự kiện khác ≡ vé không tồn tại (không lộ thông tin vé)
        Ticket t = ticketRepository.findByTicketCodeAndBooking_Event_Id(p.ticketCode(), eventId)
                .orElseThrow(() -> new AppException(ErrorCode.TICKET_NOT_FOUND));
        // Hủy vé xoay qr_secret → QR hiển thị TRƯỚC khi hủy không còn khớp chữ ký. Kiểm tra hủy TRƯỚC chữ ký để cả
        // QR động lẫn mã nhập tay đều nhận TICKET_CANCELLED.
        if (t.getBooking().getStatus() != BookingStatus.CONFIRMED) throw new AppException(ErrorCode.TICKET_CANCELLED);
        qr.verify(p, t);                                                    // chữ ký + hạn QR (chống replay)
        Event e = t.getBooking().getEvent();
        LocalDateTime now = LocalDateTime.now();
        if (now.isBefore(e.getStartTime().minusHours(openBeforeHours))) throw new AppException(ErrorCode.CHECKIN_TOO_EARLY);
        if (now.isAfter(e.getEndTime().plusHours(closeAfterHours))) throw new AppException(ErrorCode.CHECKIN_CLOSED);
        if (t.getStatus() != TicketStatus.VALID) throw new AppException(ErrorCode.TICKET_ALREADY_CHECKED_IN);
        return new Admitted(t, p.manual());
    }
}
