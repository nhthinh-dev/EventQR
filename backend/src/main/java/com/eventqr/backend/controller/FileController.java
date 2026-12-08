package com.eventqr.backend.controller;

import com.eventqr.backend.security.CustomUserDetails;
import com.eventqr.backend.service.FileAccessService;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class FileController {

    private final FileAccessService fileAccessService;

    @GetMapping("/api/files/checkins/{filename:.+}")
    @PreAuthorize("hasAnyRole('ORGANIZER','ADMIN')")
    public ResponseEntity<Resource> checkinPhoto(@PathVariable String filename,
                                                 @AuthenticationPrincipal CustomUserDetails me) {
        return fileAccessService.loadCheckinPhoto(filename, me.getUser());
    }
}
