package com.eventqr.backend.service;

import com.eventqr.backend.dto.TicketResponse;
import com.eventqr.backend.entity.Booking;
import com.eventqr.backend.entity.Event;
import com.eventqr.backend.entity.Ticket;
import com.eventqr.backend.entity.User;
import com.eventqr.backend.entity.enums.AuditAction;
import com.eventqr.backend.entity.enums.BookingStatus;
import com.eventqr.backend.entity.enums.EventStatus;
import com.eventqr.backend.entity.enums.TicketStatus;
import com.eventqr.backend.exception.AppException;
import com.eventqr.backend.exception.ErrorCode;
import com.eventqr.backend.repository.BookingRepository;
import com.eventqr.backend.repository.EventRepository;
import com.eventqr.backend.repository.TicketRepository;
import com.eventqr.backend.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class BookingService {
    private final EventRepository eventRepository;
    private final BookingRepository bookingRepository;
    private final TicketRepository ticketRepository;
    private final UserRepository userRepository;
    private final AuditService audit;

    @Transactional
    public TicketResponse book(Long eventId, User me) {
        try {
            TicketResponse r = doBook(eventId, me.getId());
            audit.success(AuditAction.BOOKING_CREATED, me, "EVENT", eventId, "ticketId=" + r.getTicketId());
            return r;
        } catch (AppException e) {
            audit.failure(AuditAction.BOOKING_FAILED, me, null, "EVENT", eventId, e.getErrorCode().name(), null);
            throw e;
        }
    }

    private TicketResponse doBook(Long eventId, Long userId) {
        // 1. Khóa bi quan sự kiện: các lượt đặt cùng sự kiện xếp hàng → không vượt sức chứa
        Event event = eventRepository.findByIdForUpdate(eventId)
                .orElseThrow(() -> new AppException(ErrorCode.EVENT_NOT_FOUND));

        if (bookingRepository.existsByUserIdAndEventIdAndStatus(userId, eventId, BookingStatus.CONFIRMED)) {
            throw new AppException(ErrorCode.ALREADY_REGISTERED);
        }
        if (event.getStatus() != EventStatus.OPEN) {
            throw new AppException(ErrorCode.EVENT_CLOSED);
        }
        if (event.getEndTime() != null && event.getEndTime().isBefore(LocalDateTime.now())) {
            throw new AppException(ErrorCode.EVENT_EXPIRED);
        }
        long taken = bookingRepository.countByEventIdAndStatus(eventId, BookingStatus.CONFIRMED);
        if (taken >= event.getCapacity()) {
            throw new AppException(ErrorCode.EVENT_FULL);
        }

        Booking booking = Booking.builder()
                .user(userRepository.getReferenceById(userId))
                .event(event)
                .status(BookingStatus.CONFIRMED)
                .build();
        try {
            booking = bookingRepository.save(booking);
        } catch (DataIntegrityViolationException e) {
            // Đề phòng UNIQUE(user_id, event_id) ở database
            throw new AppException(ErrorCode.ALREADY_REGISTERED);
        }

        Ticket ticket = ticketRepository.save(Ticket.builder()
                .booking(booking)
                .ticketCode(generateUniqueCode())
                .status(TicketStatus.VALID)
                .version(0L)
                .build());
        return TicketResponse.from(ticket);
    }

    private String generateUniqueCode() {
        int year = LocalDate.now().getYear();
        String randomStr = UUID.randomUUID().toString().substring(0, 5).toUpperCase();
        return "EVT-" + year + "-" + randomStr;
    }

    @Transactional
    public void cancelTicket(Long ticketId, User me) {
        Ticket ticket = ticketRepository.findById(ticketId)
                .orElseThrow(() -> new AppException(ErrorCode.TICKET_NOT_FOUND));
        Booking booking = ticket.getBooking();

        if (!booking.getUser().getId().equals(me.getId())) {
            audit.failure(AuditAction.ACCESS_DENIED, me, null, "TICKET", ticketId, ErrorCode.FORBIDDEN.name(), "cancel");
            throw new AppException(ErrorCode.FORBIDDEN);
        }
        if (booking.getStatus() == BookingStatus.CANCELLED) {
            return; // đã hủy
        }

        Event event = booking.getEvent();
        int deadline = event.getCancelDeadlineHours() != null ? event.getCancelDeadlineHours() : 72;
        if (LocalDateTime.now().isAfter(event.getEndTime().minusHours(deadline))) {
            throw new AppException(ErrorCode.CANCEL_TOO_LATE);
        }

        ticketRepository.delete(ticket);
        bookingRepository.delete(booking);
        audit.success(AuditAction.BOOKING_CANCELLED, me, "TICKET", ticketId, null);
    }

    @Transactional(readOnly = true)
    public List<TicketResponse> getMyBookings(Long userId) {
        return bookingRepository.findByUserId(userId).stream()
                .filter(b -> b.getStatus() == BookingStatus.CONFIRMED)
                .map(b -> ticketRepository.findByBookingUserId(userId).stream()
                        .filter(t -> t.getBooking().getId().equals(b.getId()))
                        .findFirst()
                        .map(TicketResponse::from)
                        .orElse(null))
                .filter(t -> t != null)
                .collect(Collectors.toList());
    }
}
