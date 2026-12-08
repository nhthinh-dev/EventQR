package com.eventqr.backend.service;

import com.eventqr.backend.dto.CheckInRequest;
import com.eventqr.backend.dto.CheckInResponse;
import com.eventqr.backend.entity.CheckIn;
import com.eventqr.backend.entity.Event;
import com.eventqr.backend.entity.Ticket;
import com.eventqr.backend.entity.User;
import com.eventqr.backend.entity.enums.AuditAction;
import com.eventqr.backend.entity.enums.TicketStatus;
import com.eventqr.backend.exception.AppException;
import com.eventqr.backend.exception.ErrorCode;
import com.eventqr.backend.repository.CheckInRepository;
import com.eventqr.backend.repository.TicketRepository;
import com.eventqr.backend.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
public class CheckInService {
    private final TicketRepository ticketRepository;
    private final CheckInRepository checkInRepository;
    private final UserRepository userRepository;
    private final FileStorageService fileStorageService;
    private final AuditService audit;
    private final EventAccessService eventAccess;

    @Transactional
    public CheckInResponse checkInWithPhoto(String ticketCode, Long eventId, MultipartFile photo, User me) {
        return audited(ticketCode, eventId, me, () -> doCheckIn(ticketCode, eventId, photo, true, me));
    }

    @Transactional
    public CheckInResponse checkIn(CheckInRequest req, User me) {
        return audited(req.getTicketCode(), req.getEventId(), me,
                () -> doCheckIn(req.getTicketCode(), req.getEventId(), null, false, me));
    }

    private CheckInResponse audited(String code, Long eventId, User me, java.util.function.Supplier<CheckInResponse> op) {
        eventAccess.assertCanOperate(eventId, me);   // trước khi tra vé hay lưu ảnh
        try {
            return op.get();
        } catch (AppException e) {
            audit.failure(AuditAction.CHECKIN_FAILED, me, null, "EVENT", eventId, e.getErrorCode().name(),
                    "code=" + code);
            throw e;
        }
    }

    private CheckInResponse doCheckIn(String code, Long eventId, MultipartFile photo, boolean photoRequired, User me) {
        Ticket ticket = ticketRepository.findByTicketCodeAndBooking_Event_Id(code, eventId)
                .orElseThrow(() -> new AppException(ErrorCode.TICKET_NOT_FOUND));
        Event event = ticket.getBooking().getEvent();
        if (LocalDateTime.now().isBefore(event.getStartTime().minusHours(4))) {
            throw new AppException(ErrorCode.CHECKIN_TOO_EARLY);
        }
        if (ticket.getStatus() != TicketStatus.VALID) {
            throw new AppException(ErrorCode.TICKET_ALREADY_CHECKED_IN);
        }

        String photoUrl = photoRequired ? fileStorageService.store(photo, FileStorageService.Category.CHECKIN_PHOTO) : null;
        ticket.setStatus(TicketStatus.CHECKED_IN);
        CheckIn checkIn = CheckIn.builder()
                .ticket(ticket)
                .checkedInBy(userRepository.getReferenceById(me.getId()))
                .photoUrl(photoUrl)
                .build();
        try {
            checkIn = checkInRepository.save(checkIn);
            ticketRepository.saveAndFlush(ticket);   // đẩy SQL xuống ngay để kích hoạt kiểm tra @Version
        } catch (ObjectOptimisticLockingFailureException | DataIntegrityViolationException e) {
            throw new AppException(ErrorCode.TICKET_ALREADY_CHECKED_IN);
        }
        audit.success(AuditAction.CHECKIN_SUCCESS, me, "TICKET", ticket.getId(),
                "manual=true photo=" + (photoUrl != null));
        return CheckInResponse.builder()
                .ticketCode(ticket.getTicketCode())
                .attendeeName(ticket.getBooking().getUser().getName())
                .eventTitle(event.getTitle())
                .checkedInAt(checkIn.getCheckedInAt())
                .build();
    }
}
