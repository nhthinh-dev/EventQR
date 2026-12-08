package com.eventqr.backend.service;

import com.eventqr.backend.entity.User;
import com.eventqr.backend.entity.enums.AuditAction;
import com.eventqr.backend.entity.enums.Role;
import com.eventqr.backend.exception.AppException;
import com.eventqr.backend.exception.ErrorCode;
import com.eventqr.backend.repository.EventStaffRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Điểm kiểm tra quyền DUY NHẤT cho mọi thao tác theo sự kiện (danh sách khách, soát vé, check-in, ảnh check-in). */
@Service
@RequiredArgsConstructor
public class EventAccessService {
    private final EventStaffRepository staffRepo;
    private final AuditService audit;

    public boolean canOperate(Long eventId, User user) {
        if (user == null || eventId == null) return false;
        if (user.getRole() == Role.ADMIN) return true;
        return user.getRole() == Role.ORGANIZER && staffRepo.existsByEventIdAndUserId(eventId, user.getId());
    }

    public void assertCanOperate(Long eventId, User user) {
        if (!canOperate(eventId, user)) {
            audit.failure(AuditAction.ACCESS_DENIED, user, null, "EVENT", eventId,
                    ErrorCode.NOT_EVENT_STAFF.name(), null);
            throw new AppException(ErrorCode.NOT_EVENT_STAFF);
        }
    }
}
