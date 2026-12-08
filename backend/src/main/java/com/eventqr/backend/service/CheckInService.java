package com.eventqr.backend.service;

import com.eventqr.backend.dto.CheckInRequest;
import com.eventqr.backend.dto.CheckInResponse;
import com.eventqr.backend.entity.CheckIn;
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
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

/**
 * Check-in: chống check-in 2 lần bằng 3 lớp – status == VALID (TicketGate), @Version (optimistic lock) và
 * UNIQUE(ticket_id) ở check_ins. Hai endpoint cũ giữ nguyên và cùng gọi {@link #doCheckIn}.
 */
@Service
@RequiredArgsConstructor
public class CheckInService {
    private final TicketRepository ticketRepository;
    private final CheckInRepository checkInRepository;
    private final UserRepository userRepository;
    private final FileStorageService fileStorageService;
    private final AuditService audit;
    private final TicketGate gate;

    @Transactional
    public CheckInResponse checkInWithPhoto(String ticketCode, Long eventId, MultipartFile photo, User me) {
        return doCheckIn(ticketCode, eventId, photo, true, me);
    }

    @Transactional
    public CheckInResponse checkIn(CheckInRequest req, User me) {
        return doCheckIn(req.getTicketCode(), req.getEventId(), null, false, me);
    }

    private CheckInResponse doCheckIn(String raw, Long eventId, MultipartFile photo, boolean photoRequired, User me) {
        TicketGate.Admitted admitted;
        String photoUrl;
        try {
            admitted = gate.inspect(raw, eventId, me);
            // Lưu ảnh SAU khi vé hợp lệ (không ghi đĩa cho vé sai); thiếu/sai ảnh → PHOTO_REQUIRED / INVALID_FILE_TYPE
            photoUrl = photoRequired ? fileStorageService.store(photo, FileStorageService.Category.CHECKIN_PHOTO) : null;
        } catch (AppException e) {
            if (e.getErrorCode() != ErrorCode.NOT_EVENT_STAFF) {   // đã ghi ACCESS_DENIED ở EventAccessService
                audit.failure(AuditAction.CHECKIN_FAILED, me, null, "EVENT", eventId, e.getErrorCode().name(),
                        "code=" + raw);
            }
            throw e;
        }
        Ticket ticket = admitted.ticket();

        deletePhotoIfRolledBack(photoUrl);
        try {
            ticket.setStatus(TicketStatus.CHECKED_IN);
            CheckIn checkIn = checkInRepository.save(CheckIn.builder()
                    .ticket(ticket)
                    .checkedInBy(userRepository.getReferenceById(me.getId()))
                    .photoUrl(photoUrl)
                    .build());
            ticketRepository.saveAndFlush(ticket);   // đẩy SQL xuống ngay để kích hoạt kiểm tra @Version
            audit.success(AuditAction.CHECKIN_SUCCESS, me, "TICKET", ticket.getId(),
                    "manual=" + admitted.manual() + " photo=" + (photoUrl != null));
            return CheckInResponse.builder()
                    .ticketCode(ticket.getTicketCode())
                    .attendeeName(ticket.getBooking().getUser().getName())
                    .eventTitle(ticket.getBooking().getEvent().getTitle())
                    .checkedInAt(checkIn.getCheckedInAt())
                    .build();
        } catch (ObjectOptimisticLockingFailureException | DataIntegrityViolationException e) {
            // Check-in song song, HOẶC vé vừa bị hủy (hủy tăng @Version): quét lại sẽ ra đúng lý do
            audit.failure(AuditAction.CHECKIN_FAILED, me, null, "TICKET", ticket.getId(),
                    ErrorCode.TICKET_ALREADY_CHECKED_IN.name(), "race");
            throw new AppException(ErrorCode.TICKET_ALREADY_CHECKED_IN);
        }
    }

    /** Mọi lý do rollback (tranh chấp, lỗi DB, lỗi lúc commit…) đều xóa ảnh vừa lưu → không để ảnh mồ côi. */
    private void deletePhotoIfRolledBack(String photoUrl) {
        if (photoUrl == null) return;
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status != STATUS_COMMITTED) fileStorageService.deleteQuietly(photoUrl);
            }
        });
    }
}
