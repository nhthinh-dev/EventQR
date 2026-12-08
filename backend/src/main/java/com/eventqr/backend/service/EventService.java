package com.eventqr.backend.service;

import com.eventqr.backend.dto.EventRequest;
import com.eventqr.backend.dto.EventResponse;
import com.eventqr.backend.dto.PageResponse;
import com.eventqr.backend.entity.Event;
import com.eventqr.backend.entity.User;
import com.eventqr.backend.entity.enums.BookingStatus;
import com.eventqr.backend.entity.enums.EventStatus;
import com.eventqr.backend.exception.AppException;
import com.eventqr.backend.exception.ErrorCode;
import com.eventqr.backend.repository.BookingRepository;
import com.eventqr.backend.repository.EventRepository;
import com.eventqr.backend.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class EventService {
    private final EventRepository eventRepository;
    private final BookingRepository bookingRepository;
    private final UserRepository userRepository;

    @Transactional(readOnly = true)
    public PageResponse<EventResponse> getOpenEvents(int page, int size, boolean upcoming) {
        Page<Event> eventPage;
        org.springframework.data.domain.Pageable pageable = Pages.of(page, size, org.springframework.data.domain.Sort.by(org.springframework.data.domain.Sort.Direction.DESC, "id"));
        
        if (upcoming) {
            eventPage = eventRepository.findByStartTimeAfter(java.time.LocalDateTime.now(), pageable);
        } else {
            eventPage = eventRepository.findAll(pageable);
        }
        
        List<EventResponse> content = eventPage.getContent().stream()
                .map(event -> EventResponse.from(event, bookingRepository.countByEventIdAndStatus(event.getId(), BookingStatus.CONFIRMED)))
                .collect(Collectors.toList());

        return PageResponse.<EventResponse>builder()
                .content(content)
                .page(eventPage.getNumber())
                .size(eventPage.getSize())
                .totalPages(eventPage.getTotalPages())
                .last(eventPage.isLast())
                .build();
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
    static java.time.LocalDateTime toStoredPrecision(java.time.LocalDateTime time) {
        if (time == null) {
            return null;
        }
        int subMicroNanos = time.getNano() % 1_000;
        java.time.LocalDateTime floor = time.minusNanos(subMicroNanos);
        return subMicroNanos >= 500 ? floor.plusNanos(1_000) : floor;
    }

    /** DB có CHECK (end_time > start_time): bằng nhau cũng phải bị từ chối ở đây (400), không để thành 500. */
    private static void assertValidTimeRange(java.time.LocalDateTime start, java.time.LocalDateTime end) {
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
        return status == null || status.isBlank() ? fallback : EventStatus.valueOf(status.trim().toUpperCase(java.util.Locale.ROOT));
    }

    @Transactional
    public EventResponse createEvent(EventRequest request, Long organizerId) {
        java.time.LocalDateTime startTime = toStoredPrecision(request.getStartTime());
        java.time.LocalDateTime endTime = toStoredPrecision(request.getEndTime());
        assertValidTimeRange(startTime, endTime);
        User organizer = userRepository.findById(organizerId).orElseThrow(() -> new AppException(ErrorCode.FORBIDDEN));
        
        Event event = Event.builder()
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
                .build();
                
        event = eventRepository.save(event);
        return EventResponse.from(event, 0);
    }
    
    @Transactional
    public EventResponse updateEvent(Long id, EventRequest request, Long organizerId) {
        Event event = eventRepository.findById(id).orElseThrow(() -> new AppException(ErrorCode.EVENT_NOT_FOUND));
        java.time.LocalDateTime startTime = toStoredPrecision(request.getStartTime());
        java.time.LocalDateTime endTime = toStoredPrecision(request.getEndTime());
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
        long taken = bookingRepository.countByEventIdAndStatus(id, BookingStatus.CONFIRMED);
        return EventResponse.from(event, taken);
    }
    
    @Transactional
    public void deleteEvent(Long id, Long userId, String userRole) {
        Event event = eventRepository.findById(id).orElseThrow(() -> new AppException(ErrorCode.EVENT_NOT_FOUND));
        if (!event.getOrganizer().getId().equals(userId) && !"ADMIN".equals(userRole)) {
            throw new AppException(ErrorCode.FORBIDDEN);
        }
        long bookingsCount = bookingRepository.countByEventIdAndStatus(id, BookingStatus.CONFIRMED);
        if (bookingsCount > 0) {
            throw new AppException(ErrorCode.EVENT_HAS_BOOKINGS);
        }
        eventRepository.delete(event);
    }
}
