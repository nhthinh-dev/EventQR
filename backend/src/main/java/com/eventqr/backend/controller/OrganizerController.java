package com.eventqr.backend.controller;

import com.eventqr.backend.dto.AttendeeResponse;
import com.eventqr.backend.dto.CheckInHistoryResponse;
import com.eventqr.backend.dto.OrganizerEventResponse;
import com.eventqr.backend.security.CustomUserDetails;
import com.eventqr.backend.service.OrganizerService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class OrganizerController {

    private final OrganizerService organizerService;

    @GetMapping("/organizer/events")
    @PreAuthorize("hasRole('ORGANIZER')")
    public ResponseEntity<List<OrganizerEventResponse>> getMyEvents(@AuthenticationPrincipal CustomUserDetails me) {
        return ResponseEntity.ok(organizerService.getMyEvents(me.getUser()));
    }

    @GetMapping("/events/{id}/attendees")
    @PreAuthorize("hasAnyRole('ORGANIZER','ADMIN')")
    public ResponseEntity<List<AttendeeResponse>> getEventAttendees(@PathVariable Long id,
                                                                    @AuthenticationPrincipal CustomUserDetails me) {
        return ResponseEntity.ok(organizerService.getEventAttendees(id, me.getUser()));
    }

    @GetMapping("/organizer/check-ins/recent")
    @PreAuthorize("hasRole('ORGANIZER')")
    public ResponseEntity<List<CheckInHistoryResponse>> getRecentCheckIns(@AuthenticationPrincipal CustomUserDetails me) {
        return ResponseEntity.ok(organizerService.getRecentCheckIns(me.getUser()));
    }
}
