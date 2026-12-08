package com.eventqr.backend.service;

import com.eventqr.backend.dto.TicketResponse;
import com.eventqr.backend.dto.TicketVerifyResponse;
import com.eventqr.backend.entity.Ticket;
import com.eventqr.backend.entity.User;
import com.eventqr.backend.entity.enums.AuditAction;
import com.eventqr.backend.entity.enums.BookingStatus;
import com.eventqr.backend.exception.AppException;
import com.eventqr.backend.exception.ErrorCode;
import com.eventqr.backend.repository.TicketRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class TicketService {
    private final TicketRepository ticketRepository;
    private final AuditService audit;
    private final TicketGate gate;

    /** Chỉ vé có booking CONFIRMED: vé đã hủy (mềm) vẫn "biến mất" khỏi danh sách như trước. */
    @Transactional(readOnly = true)
    public List<TicketResponse> getMyTickets(Long userId) {
        return ticketRepository.findByBookingUserIdAndBookingStatusOrderByIdAsc(userId, BookingStatus.CONFIRMED)
                .stream().map(TicketResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public TicketResponse getTicketDetail(Long ticketId, User me) {
        Ticket ticket = ticketRepository.findById(ticketId)
                .orElseThrow(() -> new AppException(ErrorCode.TICKET_NOT_FOUND));
        if (!ticket.getBooking().getUser().getId().equals(me.getId())) {
            audit.failure(AuditAction.ACCESS_DENIED, me, null, "TICKET", ticketId, ErrorCode.FORBIDDEN.name(), "view");
            throw new AppException(ErrorCode.FORBIDDEN);
        }
        return TicketResponse.from(ticket);
    }

    /** Chỉ ghi log khi THẤT BẠI (quét thử thành công rất nhiều, không cần lưu). */
    @Transactional(readOnly = true)
    public TicketVerifyResponse verifyTicket(String code, Long eventId, User me) {
        Ticket ticket;
        try {
            ticket = gate.inspect(code, eventId, me).ticket();
        } catch (AppException e) {
            if (e.getErrorCode() != ErrorCode.NOT_EVENT_STAFF) {   // đã ghi ACCESS_DENIED ở EventAccessService
                audit.failure(AuditAction.TICKET_VERIFY_FAILED, me, null, "EVENT", eventId, e.getErrorCode().name(),
                        "code=" + code);
            }
            throw e;
        }
        return TicketVerifyResponse.builder()
                .ticketCode(ticket.getTicketCode())
                .attendeeName(ticket.getBooking().getUser().getName())
                .attendeeEmail(ticket.getBooking().getUser().getEmail())
                .attendeePhone(TicketVerifyResponse.maskPhone(ticket.getBooking().getUser().getPhone()))
                .attendeeDob(ticket.getBooking().getUser().getDob())
                .eventTitle(ticket.getBooking().getEvent().getTitle())
                .status(ticket.getStatus().name())
                .build();
    }
}
