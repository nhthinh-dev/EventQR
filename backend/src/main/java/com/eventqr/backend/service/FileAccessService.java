package com.eventqr.backend.service;

import com.eventqr.backend.entity.CheckIn;
import com.eventqr.backend.entity.User;
import com.eventqr.backend.exception.AppException;
import com.eventqr.backend.exception.ErrorCode;
import com.eventqr.backend.repository.CheckInRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.regex.Pattern;

/** Phục vụ ảnh check-in RIÊNG TƯ: chỉ ADMIN hoặc organizer được giao sự kiện của lượt check-in đó. */
@Service
@RequiredArgsConstructor
public class FileAccessService {
    /** UUID + đuôi ảnh; không phân biệt hoa/thường (ảnh cũ có thể là .JPG/.jpeg). Chặn mọi path traversal. */
    private static final Pattern FILENAME = Pattern.compile("(?i)^[0-9a-f-]{36}\\.(jpg|jpeg|png)$");

    private final CheckInRepository checkInRepository;
    private final EventAccessService eventAccess;
    private final FileStorageService storage;

    @Transactional(readOnly = true)
    public ResponseEntity<Resource> loadCheckinPhoto(String filename, User me) {
        if (filename == null || !FILENAME.matcher(filename).matches()) {
            throw new AppException(ErrorCode.FILE_NOT_FOUND);
        }
        CheckIn ci = checkInRepository.findByPhotoUrl(FileStorageService.CHECKIN_PHOTO_PREFIX + filename)
                .orElseThrow(() -> new AppException(ErrorCode.FILE_NOT_FOUND));
        eventAccess.assertCanOperate(ci.getTicket().getBooking().getEvent().getId(), me);

        Path dir = storage.checkinPhotoDir();
        Path file = dir.resolve(filename).normalize();
        if (!file.startsWith(dir) || !Files.isRegularFile(file)) {
            throw new AppException(ErrorCode.FILE_NOT_FOUND);
        }
        MediaType type = filename.toLowerCase(Locale.ROOT).endsWith(".png") ? MediaType.IMAGE_PNG : MediaType.IMAGE_JPEG;
        return ResponseEntity.ok()
                .contentType(type)
                // Quyền có thể bị thu hồi bất cứ lúc nào: không để thiết bị/proxy giữ bản sao
                .cacheControl(CacheControl.noStore())
                .header(HttpHeaders.PRAGMA, "no-cache")
                .header("X-Content-Type-Options", "nosniff")
                .body(new FileSystemResource(file));
    }
}
