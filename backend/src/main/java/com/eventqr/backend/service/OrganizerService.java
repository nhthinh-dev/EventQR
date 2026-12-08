package com.eventqr.backend.service;

import com.eventqr.backend.dto.AttendeeResponse;
import com.eventqr.backend.dto.CheckInHistoryResponse;
import com.eventqr.backend.dto.OrganizerEventResponse;
import com.eventqr.backend.entity.Ticket;
import com.eventqr.backend.entity.User;
import com.eventqr.backend.entity.enums.BookingStatus;
import com.eventqr.backend.exception.AppException;
import com.eventqr.backend.exception.ErrorCode;
import com.eventqr.backend.repository.BookingRepository;
import com.eventqr.backend.repository.CheckInRepository;
import com.eventqr.backend.repository.CheckInRepository.CheckInView;
import com.eventqr.backend.repository.EventRepository;
import com.eventqr.backend.repository.EventStaffRepository;
import com.eventqr.backend.repository.TicketRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class OrganizerService {
    private final EventRepository eventRepository;
    private final EventStaffRepository staffRepository;
    private final BookingRepository bookingRepository;
    private final TicketRepository ticketRepository;
    private final CheckInRepository checkInRepository;
    private final EventAccessService eventAccess;

    /** Chỉ các sự kiện organizer được PHÂN CÔNG (không còn findAll). Đếm bằng COUNT, không tải cả danh sách. */
    @Transactional(readOnly = true)
    public List<OrganizerEventResponse> getMyEvents(User me) {
        return staffRepository.findEventsOfStaff(me.getId()).stream().map(event -> OrganizerEventResponse.builder()
                .id(event.getId())
                .title(event.getTitle())
                .startTime(event.getStartTime())
                .capacity(event.getCapacity())
                .registeredCount(bookingRepository.countByEventIdAndStatus(event.getId(), BookingStatus.CONFIRMED))
                .checkedInCount(checkInRepository.countByTicketBookingEventId(event.getId()))
                .status(event.getStatus().name())
                .build()).toList();
    }

    /**
     * Kiểm tra quyền TRƯỚC khi tra sự kiện: organizer không được giao nhận 403 dù sự kiện có tồn tại hay không
     * (không lộ id hợp lệ); ADMIN mới thấy 404. Hai query cố định (vé + người đặt, check-in) thay vì N+1.
     */
    @Transactional(readOnly = true)
    public List<AttendeeResponse> getEventAttendees(Long eventId, User me) {
        eventAccess.assertCanOperate(eventId, me);
        if (!eventRepository.existsById(eventId)) {
            throw new AppException(ErrorCode.EVENT_NOT_FOUND);
        }
        Map<Long, CheckInView> checkIns = checkInRepository.findViewsByEventId(eventId).stream()
                .collect(Collectors.toMap(CheckInView::getTicketId, Function.identity(), (a, b) -> a));

        return ticketRepository.findByBooking_Event_IdAndBooking_StatusOrderByIdAsc(eventId, BookingStatus.CONFIRMED)
                .stream().map(t -> toAttendee(t, checkIns.get(t.getId()))).toList();
    }

    private static AttendeeResponse toAttendee(Ticket t, CheckInView ci) {
        User u = t.getBooking().getUser();
        return AttendeeResponse.builder()
                .name(u.getName())
                .email(u.getEmail())
                .ticketStatus(t.getStatus().name())
                .checkedInAt(ci != null ? ci.getCheckedInAt() : null)
                .photoUrl(ci != null ? ci.getPhotoUrl() : null)
                .build();
    }

    @Transactional(readOnly = true)
    public List<CheckInHistoryResponse> getRecentCheckIns(User me) {
        return checkInRepository.findTop5ByCheckedInByIdOrderByCheckedInAtDesc(me.getId()).stream()
                .map(CheckInHistoryResponse::brief).toList();
    }
}
