package com.eventqr.backend.service;

import com.eventqr.backend.dto.AuditLogResponse;
import com.eventqr.backend.dto.CheckInHistoryResponse;
import com.eventqr.backend.dto.PageResponse;
import com.eventqr.backend.dto.UserAdminResponse;
import com.eventqr.backend.dto.UserCreateRequest;
import com.eventqr.backend.entity.Event;
import com.eventqr.backend.entity.User;
import com.eventqr.backend.entity.enums.AuditAction;
import com.eventqr.backend.entity.enums.Role;
import com.eventqr.backend.exception.AppException;
import com.eventqr.backend.exception.ErrorCode;
import com.eventqr.backend.repository.AuditLogRepository;
import com.eventqr.backend.repository.CheckInRepository;
import com.eventqr.backend.repository.EventRepository;
import com.eventqr.backend.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class AdminService {
    private final UserRepository userRepository;
    private final CheckInRepository checkInRepository;
    private final EventRepository eventRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuditService audit;
    private final AuditLogRepository auditLogRepository;

    public List<UserAdminResponse> getAllUsers() {
        return userRepository.findAll().stream().map(AdminService::toResponse).toList();
    }

    private static UserAdminResponse toResponse(User u) {
        return UserAdminResponse.builder()
                .id(u.getId())
                .name(u.getName())
                .email(u.getEmail())
                .phone(u.getPhone())
                .dob(u.getDob())
                .role(u.getRole().name())
                .isActive(u.getIsActive())
                .createdAt(u.getCreatedAt())
                .build();
    }

    @Transactional
    public UserAdminResponse createUser(UserCreateRequest req, User admin) {
        String email = AuthService.normalizeEmail(req.getEmail());
        if (userRepository.findByEmail(email).isPresent()) {
            throw new AppException(ErrorCode.EMAIL_ALREADY_EXISTS);
        }
        Role role;
        try {
            role = Role.valueOf(req.getRole());
        } catch (IllegalArgumentException | NullPointerException e) {
            throw new AppException(ErrorCode.INVALID_ROLE);
        }
        if (role != Role.USER && role != Role.ORGANIZER) {
            throw new AppException(ErrorCode.INVALID_ROLE);
        }
        PasswordPolicy.validateNew(req.getPassword());

        User user = userRepository.save(User.builder()
                .name(req.getName().trim())
                .email(email)
                .password(passwordEncoder.encode(req.getPassword()))
                .role(role)
                .build());
        audit.success(AuditAction.USER_CREATED, admin, "USER", user.getId(), "role=" + role);
        return toResponse(user);
    }

    @Transactional(readOnly = true)
    public PageResponse<CheckInHistoryResponse> getAllCheckIns(int page, int size) {
        return Pages.toResponse(checkInRepository.findAllByOrderByCheckedInAtDesc(Pages.of(page, size)),
                CheckInHistoryResponse::from);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> getEventsCheckInSummary() {
        List<Event> events = eventRepository.findAll(Sort.by(Sort.Direction.DESC, "id"));
        return events.stream().map(event -> {
            Map<String, Object> map = new HashMap<>();
            map.put("id", event.getId());
            map.put("title", event.getTitle());
            map.put("imageUrl", event.getImageUrl());
            map.put("checkInCount", checkInRepository.countByTicketBookingEventId(event.getId()));
            return map;
        }).toList();
    }

    @Transactional(readOnly = true)
    public PageResponse<CheckInHistoryResponse> getCheckInsByEvent(Long eventId, int page, int size) {
        return Pages.toResponse(
                checkInRepository.findByTicketBookingEventIdOrderByCheckedInAtDesc(eventId, Pages.of(page, size)),
                CheckInHistoryResponse::from);
    }

    /**
     * Khóa và thu hồi phiên trong MỘT giao dịch: nếu khóa đã commit mà bước tăng token_version lỗi, token cũ sẽ
     * dùng lại được ngay khi tài khoản được mở khóa. Tăng ở CẢ khóa lẫn mở khóa: token phát hành trước lần khóa
     * không bao giờ sống lại (mở khóa xong user chỉ cần đăng nhập lại).
     */
    @Transactional
    public void toggleUserLock(Long id, User admin) {
        // Cập nhật đúng cột is_active, nguyên tử trong DB (không đọc-sửa-ghi cả entity)
        if (userRepository.toggleActive(id) == 0) {
            throw new AppException(ErrorCode.USER_NOT_FOUND);
        }
        userRepository.bumpTokenVersion(id);
        audit.success(AuditAction.USER_LOCK_TOGGLED, admin, "USER", id, null);
    }

    @Transactional(readOnly = true)
    public PageResponse<AuditLogResponse> getAuditLogs(AuditAction action, int page, int size) {
        Pageable p = Pages.of(page, size);
        return Pages.toResponse(action == null
                ? auditLogRepository.findAllByOrderByCreatedAtDescIdDesc(p)
                : auditLogRepository.findByActionOrderByCreatedAtDescIdDesc(action, p), AuditLogResponse::from);
    }
}
