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
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.persistence.PersistenceContext;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Service
public class BookingService {
    private final EventRepository eventRepository;
    private final BookingRepository bookingRepository;
    private final TicketRepository ticketRepository;
    private final UserRepository userRepository;
    private final TicketCodeGenerator codeGen;
    private final AuditService audit;
    /**
     * Chỉ cấp qr_secret (bắt buộc QR động) khi app QR động đã tới tay người dùng: app cũ chỉ hiển thị ticketCode,
     * mà vé có secret thì từ chối mã tĩnh → khách dùng app cũ sẽ không check-in được.
     */
    private boolean issueSecrets;   // không final: test bật/tắt trên bean thật

    @PersistenceContext
    private EntityManager entityManager;

    public BookingService(EventRepository eventRepository, BookingRepository bookingRepository,
                          TicketRepository ticketRepository, UserRepository userRepository,
                          TicketCodeGenerator codeGen, AuditService audit,
                          @Value("${app.qr.issue-secrets:false}") boolean issueSecrets) {
        this.eventRepository = eventRepository;
        this.bookingRepository = bookingRepository;
        this.ticketRepository = ticketRepository;
        this.userRepository = userRepository;
        this.codeGen = codeGen;
        this.audit = audit;
        this.issueSecrets = issueSecrets;
    }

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

        // DB có UNIQUE(user_id, event_id): đặt lại sau khi hủy thì TÁI KÍCH HOẠT booking cũ (giữ lịch sử)
        Optional<Booking> existing = bookingRepository.findByUserIdAndEventId(userId, eventId);
        if (existing.isPresent() && existing.get().getStatus() == BookingStatus.CONFIRMED) {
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

        Booking booking = existing.orElseGet(() -> Booking.builder()
                .user(userRepository.getReferenceById(userId))
                .event(event)
                .build());
        booking.setStatus(BookingStatus.CONFIRMED);
        try {
            booking = bookingRepository.saveAndFlush(booking);
        } catch (DataIntegrityViolationException e) {
            throw new AppException(ErrorCode.ALREADY_REGISTERED);   // đặt song song cùng user + sự kiện
        }

        final Booking b = booking;
        Ticket ticket = ticketRepository.findByBookingId(b.getId())
                .orElseGet(() -> Ticket.builder().booking(b).version(0L).build());
        ticket.setTicketCode(uniqueCode());              // vé đặt lại nhận mã MỚI, mã cũ vô hiệu
        ticket.setQrSecret(issueSecrets ? codeGen.newQrSecret() : null);
        ticket.setStatus(TicketStatus.VALID);
        return TicketResponse.from(ticketRepository.save(ticket));
    }

    /** UNIQUE(ticket_code) trong DB vẫn là chốt chặn cuối; 60 bit nên trùng gần như không xảy ra. */
    private String uniqueCode() {
        for (int i = 0; i < 5; i++) {
            String c = codeGen.newTicketCode();
            if (!ticketRepository.existsByTicketCode(c)) return c;
        }
        throw new AppException(ErrorCode.INTERNAL_ERROR);
    }

    /**
     * Hủy MỀM: booking → CANCELLED, giữ vé + booking để truy vết (trước đây xóa cứng). Ghế được trả lại vì mọi
     * chỗ đếm chỗ đều lọc CONFIRMED.
     */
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
        // Khóa hàng ticket + tăng @Version (kể cả vé chưa có qr_secret):
        //  - check-in đã commit trước → refresh đọc thấy CHECKED_IN → từ chối hủy;
        //  - check-in đang chạy (đã đọc version cũ) → saveAndFlush của nó lỗi optimistic lock → không check-in được.
        // Thiếu bước này: hủy chỉ ghi Booking còn check-in ghi Ticket → cả hai cùng commit, khách vào cửa mà ghế bị trả.
        entityManager.refresh(ticket, LockModeType.PESSIMISTIC_FORCE_INCREMENT);
        if (ticket.getStatus() == TicketStatus.CHECKED_IN) {
            audit.failure(AuditAction.BOOKING_FAILED, me, null, "TICKET", ticketId,
                    ErrorCode.TICKET_CANNOT_CANCEL.name(), "cancel");
            throw new AppException(ErrorCode.TICKET_CANNOT_CANCEL);
        }

        Event event = booking.getEvent();
        int deadline = event.getCancelDeadlineHours() != null ? event.getCancelDeadlineHours() : 72;
        if (LocalDateTime.now().isAfter(event.getEndTime().minusHours(deadline))) {
            throw new AppException(ErrorCode.CANCEL_TOO_LATE);
        }

        booking.setStatus(BookingStatus.CANCELLED);
        if (ticket.getQrSecret() != null) {
            ticket.setQrSecret(codeGen.newQrSecret());   // vô hiệu hóa QR động đang hiển thị / đã chụp
        }
        audit.success(AuditAction.BOOKING_CANCELLED, me, "TICKET", ticketId, null);
    }

    @Transactional(readOnly = true)
    public List<TicketResponse> getMyBookings(Long userId) {
        return ticketRepository.findByBookingUserIdAndBookingStatusOrderByIdAsc(userId, BookingStatus.CONFIRMED)
                .stream().map(TicketResponse::from).toList();
    }
}
