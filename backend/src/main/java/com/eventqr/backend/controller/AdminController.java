package com.eventqr.backend.controller;

import com.eventqr.backend.dto.AuditLogResponse;
import com.eventqr.backend.dto.CheckInHistoryResponse;
import com.eventqr.backend.dto.PageResponse;
import com.eventqr.backend.dto.UserAdminResponse;
import com.eventqr.backend.dto.UserCreateRequest;
import com.eventqr.backend.entity.enums.AuditAction;
import com.eventqr.backend.security.CustomUserDetails;
import com.eventqr.backend.service.AdminService;
import com.eventqr.backend.service.EventService;
import com.eventqr.backend.service.FileStorageService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;

@RestController
@PreAuthorize("hasRole('ADMIN')")
@RequestMapping("/api/admin")
@RequiredArgsConstructor
public class AdminController {

    private final FileStorageService fileStorageService;
    private final AdminService adminService;
    private final EventService eventService;

    @GetMapping("/users")
    public ResponseEntity<List<UserAdminResponse>> getAllUsers() {
        return ResponseEntity.ok(adminService.getAllUsers());
    }

    @PostMapping("/users")
    public ResponseEntity<UserAdminResponse> createUser(@Valid @RequestBody UserCreateRequest request,
                                                        @AuthenticationPrincipal CustomUserDetails me) {
        return new ResponseEntity<>(adminService.createUser(request, me.getUser()), HttpStatus.CREATED);
    }

    @GetMapping("/events-checkin-summary")
    public ResponseEntity<List<Map<String, Object>>> getEventsCheckInSummary() {
        return ResponseEntity.ok(adminService.getEventsCheckInSummary());
    }

    @GetMapping("/events/{eventId}/check-ins")
    public ResponseEntity<PageResponse<CheckInHistoryResponse>> getCheckInsByEvent(
            @PathVariable Long eventId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(adminService.getCheckInsByEvent(eventId, page, size));
    }

    /** Danh sách id organizer được giao sự kiện (form sửa sự kiện điền sẵn). */
    @GetMapping("/events/{eventId}/staff")
    public ResponseEntity<List<Long>> getEventStaff(@PathVariable Long eventId) {
        return ResponseEntity.ok(eventService.getStaffIds(eventId));
    }

    @GetMapping("/check-ins")
    public ResponseEntity<PageResponse<CheckInHistoryResponse>> getAllCheckIns(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(adminService.getAllCheckIns(page, size));
    }

    @PostMapping("/users/{id}/toggle-lock")
    public ResponseEntity<Void> toggleUserLock(@PathVariable Long id, @AuthenticationPrincipal CustomUserDetails me) {
        adminService.toggleUserLock(id, me.getUser());
        return ResponseEntity.noContent().build();
    }

    @PostMapping(value = "/upload-image", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<Map<String, String>> uploadImage(@RequestParam("file") MultipartFile file) {
        return ResponseEntity.ok(Map.of("imageUrl", fileStorageService.store(file, FileStorageService.Category.EVENT_IMAGE)));
    }

    /** Nhật ký truy vết, mới nhất trước; lọc theo action (tùy chọn). */
    @GetMapping("/audit-logs")
    public ResponseEntity<PageResponse<AuditLogResponse>> getAuditLogs(
            @RequestParam(required = false) AuditAction action,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(adminService.getAuditLogs(action, page, size));
    }
}
