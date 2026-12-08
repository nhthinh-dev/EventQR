package com.eventqr.backend.service;

import com.eventqr.backend.dto.EventRequest;
import com.eventqr.backend.dto.EventResponse;
import com.eventqr.backend.dto.PageResponse;
import com.eventqr.backend.entity.Event;
import com.eventqr.backend.entity.EventStaff;
import com.eventqr.backend.entity.User;
import com.eventqr.backend.entity.enums.AuditAction;
import com.eventqr.backend.entity.enums.BookingStatus;
import com.eventqr.backend.entity.enums.EventStatus;
import com.eventqr.backend.entity.enums.Role;
import com.eventqr.backend.exception.AppException;
import com.eventqr.backend.exception.ErrorCode;
import com.eventqr.backend.repository.BookingRepository;
import com.eventqr.backend.repository.EventRepository;
import com.eventqr.backend.repository.EventStaffRepository;
import com.eventqr.backend.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class EventService {
    private final EventRepository eventRepository;
    private final BookingRepository bookingRepository;
    private final UserRepository userRepository;
    private final EventStaffRepository staffRepository;
    private final AuditService audit;

    @Transactional(readOnly = true)
    public PageResponse<EventResponse> getOpenEvents(int page, int size, boolean upcoming) {
        Pageable pageable = Pages.of(page, size, Sort.by(Sort.Direction.DESC, "id"));
        Page<Event> eventPage = upcoming
                ? eventRepository.findByStartTimeAfter(LocalDateTime.now(), pageable)
                : eventRepository.findAll(pageable);
        return Pages.toResponse(eventPage,
                event -> EventResponse.from(event, bookingRepository.countByEventIdAndStatus(event.getId(), BookingStatus.CONFIRMED)));
    }

    @Transactional(readOnly = true)
    public EventResponse getEventDetail(Long id) {
        Event event = eventRepository.findById(id).orElseThrow(() -> new AppException(ErrorCode.EVENT_NOT_FOUND));
        long taken = bookingRepository.countByEventIdAndStatus(id, BookingStatus.CONFIRMED);
        return EventResponse.from(event, taken);
    }

    /**
     * Chính sách của ỨNG DỤNG (không phụ thuộc DB): cột thời gian là DATETIME(6) – lưu đến micro giây – và phần
     * dưới micro giây luôn được làm TRÒN nửa lên NGAY TẠI ĐÂY, trước khi so sánh và trước khi lưu. Giá trị gửi
     * xuống JDBC vì vậy đã đúng độ chính xác của cột, nên chế độ của phiên MySQL (làm tròn mặc định hay
     * TIME_TRUNCATE_FRACTIONAL) không còn tác dụng: DB lưu đúng giá trị đã kiểm tra. App Flutter gửi tối đa
     * micro giây (Dart DateTime) nên không bị ảnh hưởng.
     */
    static LocalDateTime toStoredPrecision(LocalDateTime time) {
        if (time == null) {
            return null;
        }
        int subMicroNanos = time.getNano() % 1_000;
        LocalDateTime floor = time.minusNanos(subMicroNanos);
        return subMicroNanos >= 500 ? floor.plusNanos(1_000) : floor;
    }

    /** DB có CHECK (end_time > start_time): bằng nhau cũng phải bị từ chối ở đây (400), không để thành 500. */
    private static void assertValidTimeRange(LocalDateTime start, LocalDateTime end) {
        if (start == null || end == null || !end.isAfter(start)) {
            throw new AppException(ErrorCode.VALIDATION_ERROR);
        }
    }

    /** Ảnh nội bộ không được chứa ".." (chống path traversal khi phục vụ tệp). */
    private static String validImageUrl(String imageUrl) {
        if (imageUrl != null && imageUrl.contains("..")) {
            throw new AppException(ErrorCode.VALIDATION_ERROR);
        }
        return imageUrl;
    }

    /** DTO đã kiểm tra OPEN|CLOSED (không phân biệt hoa/thường); null → giữ mặc định. */
    private static EventStatus parseStatus(String status, EventStatus fallback) {
        return status == null || status.isBlank() ? fallback
                : EventStatus.valueOf(status.trim().toUpperCase(Locale.ROOT));
    }

    @Transactional
    public EventResponse createEvent(EventRequest request, User me) {
        LocalDateTime startTime = toStoredPrecision(request.getStartTime());
        LocalDateTime endTime = toStoredPrecision(request.getEndTime());
        assertValidTimeRange(startTime, endTime);
        User organizer = userRepository.findById(me.getId()).orElseThrow(() -> new AppException(ErrorCode.FORBIDDEN));

        Event event = eventRepository.save(Event.builder()
                .organizer(organizer)
                .title(request.getTitle())
                .description(request.getDescription())
                .imageUrl(validImageUrl(request.getImageUrl()))
                .location(request.getLocation())
                .startTime(startTime)
                .endTime(endTime)
                .capacity(request.getCapacity())
                .cancelDeadlineHours(request.getCancelDeadlineHours() != null ? request.getCancelDeadlineHours() : 72)
                .status(parseStatus(request.getStatus(), EventStatus.OPEN))
                .build());
        // null → giữ hành vi cũ: mọi ORGANIZER đang hoạt động đều được giao
        List<User> staff = request.getStaffIds() == null
                ? userRepository.findByRoleAndIsActiveTrue(Role.ORGANIZER)
                : resolveOrganizers(request.getStaffIds());
        assignStaff(event, staff);
        audit.success(AuditAction.EVENT_CREATED, me, "EVENT", event.getId(), "staff=" + staff.size());
        return EventResponse.from(event, 0);
    }

    @Transactional
    public EventResponse updateEvent(Long id, EventRequest request, User me) {
        Event event = eventRepository.findById(id).orElseThrow(() -> new AppException(ErrorCode.EVENT_NOT_FOUND));
        LocalDateTime startTime = toStoredPrecision(request.getStartTime());
        LocalDateTime endTime = toStoredPrecision(request.getEndTime());
        assertValidTimeRange(startTime, endTime);

        event.setTitle(request.getTitle());
        event.setDescription(request.getDescription());
        event.setImageUrl(validImageUrl(request.getImageUrl()));
        event.setLocation(request.getLocation());
        event.setStartTime(startTime);
        event.setEndTime(endTime);
        event.setCapacity(request.getCapacity());
        if (request.getCancelDeadlineHours() != null) event.setCancelDeadlineHours(request.getCancelDeadlineHours());
        event.setStatus(parseStatus(request.getStatus(), event.getStatus()));

        event = eventRepository.save(event);
        String details = null;
        if (request.getStaffIds() != null) {          // null → giữ nguyên; [] → thu hồi toàn bộ
            List<User> staff = resolveOrganizers(request.getStaffIds());
            staffRepository.deleteByEventId(id);
            assignStaff(event, staff);
            details = "staff=" + staff.size();
        }
        audit.success(AuditAction.EVENT_UPDATED, me, "EVENT", id, details);
        long taken = bookingRepository.countByEventIdAndStatus(id, BookingStatus.CONFIRMED);
        return EventResponse.from(event, taken);
    }

    @Transactional
    public void deleteEvent(Long id, User me) {
        Event event = eventRepository.findById(id).orElseThrow(() -> new AppException(ErrorCode.EVENT_NOT_FOUND));
        // Không xóa lịch sử đặt vé: có BẤT KỲ booking nào (kể cả đã hủy mềm) → 409; muốn ẩn thì đặt status CLOSED
        if (bookingRepository.existsByEventId(id)) {
            throw new AppException(ErrorCode.EVENT_HAS_BOOKINGS);
        }
        staffRepository.deleteByEventId(id);
        eventRepository.delete(event);
        audit.success(AuditAction.EVENT_DELETED, me, "EVENT", id, null);
    }

    @Transactional(readOnly = true)
    public List<Long> getStaffIds(Long eventId) {
        if (!eventRepository.existsById(eventId)) {
            throw new AppException(ErrorCode.EVENT_NOT_FOUND);
        }
        return staffRepository.findStaffIds(eventId);
    }

    /** Mỗi id phải là một user role ORGANIZER đang tồn tại; sai bất kỳ id nào → 400, không gán gì. */
    private List<User> resolveOrganizers(List<Long> ids) {
        Set<Long> unique = new LinkedHashSet<>(ids);
        List<User> users = userRepository.findAllById(unique);
        if (users.size() != unique.size() || users.stream().anyMatch(u -> u.getRole() != Role.ORGANIZER)) {
            throw new AppException(ErrorCode.VALIDATION_ERROR);
        }
        return users;
    }

    private void assignStaff(Event event, List<User> staff) {
        staffRepository.saveAll(staff.stream()
                .map(u -> EventStaff.builder().event(event).user(u).build())
                .toList());
    }
}
