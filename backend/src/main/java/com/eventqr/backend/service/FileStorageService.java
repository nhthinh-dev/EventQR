package com.eventqr.backend.service;

import com.eventqr.backend.exception.AppException;
import com.eventqr.backend.exception.ErrorCode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Iterator;
import java.util.UUID;

/**
 * Lưu ảnh upload. Không tin Content-Type hay tên file do client gửi: định dạng xác định bằng MAGIC BYTES, rồi giải
 * mã thật (có giới hạn kích thước) để loại file cụt/hỏng; tên file do server sinh (UUID + đuôi chuẩn).
 */
@Service
public class FileStorageService {

    /** Chặn "bom" kích thước: ảnh khai báo quá nhiều điểm ảnh bị từ chối trước khi cấp phát bộ nhớ giải mã. */
    static final long MAX_PIXELS = 40_000_000L;

    /** Ảnh sự kiện: công khai. Ảnh check-in: riêng tư, chỉ tải qua API có kiểm tra quyền. */
    public enum Category { EVENT_IMAGE, CHECKIN_PHOTO }

    public static final String EVENT_IMAGE_PREFIX = "/uploads/events/";
    public static final String CHECKIN_PHOTO_PREFIX = "/api/files/checkins/";

    private final Path eventImageDir;
    private final Path checkinPhotoDir;

    public FileStorageService(@Value("${app.upload.dir}") String uploadDir,
                              @Value("${app.upload.private-dir}") String privateDir) {
        this.eventImageDir = createDir(Paths.get(uploadDir, "events").toString());
        this.checkinPhotoDir = createDir(privateDir);
        // Thư mục riêng tư KHÔNG được nằm trong cây phục vụ tĩnh (dù WebConfig chỉ phục vụ /uploads/events/**)
        if (checkinPhotoDir.startsWith(eventImageDir)) {
            throw new IllegalStateException("app.upload.private-dir không được nằm trong " + eventImageDir);
        }
    }

    /** Thư mục chứa ảnh check-in (để FileAccessService đọc). */
    public Path checkinPhotoDir() {
        return checkinPhotoDir;
    }

    static Path createDir(String dir) {
        Path p = Paths.get(dir).toAbsolutePath().normalize();
        try {
            Files.createDirectories(p);
        } catch (IOException ex) {
            throw new UncheckedIOException("Không tạo được thư mục lưu tệp " + p, ex);
        }
        return p;
    }

    /** Kiểm tra + lưu ảnh; trả về URL tương đối mà client dùng để tải lại. */
    public String store(MultipartFile file, Category category) {
        return switch (category) {
            case EVENT_IMAGE -> EVENT_IMAGE_PREFIX + storeImage(file, eventImageDir);
            case CHECKIN_PHOTO -> CHECKIN_PHOTO_PREFIX + storeImage(file, checkinPhotoDir);
        };
    }

    /** Xóa ảnh check-in vừa lưu (dọn khi giao dịch check-in thất bại). Không bao giờ ném lỗi. */
    public void deleteQuietly(String url) {
        if (url == null || !url.startsWith(CHECKIN_PHOTO_PREFIX)) return;
        try {
            Path p = checkinPhotoDir.resolve(url.substring(CHECKIN_PHOTO_PREFIX.length())).normalize();
            if (p.startsWith(checkinPhotoDir)) Files.deleteIfExists(p);
        } catch (IOException | RuntimeException ignored) {
            // file mồ côi không ảnh hưởng nghiệp vụ
        }
    }

    /** Kiểm tra + lưu ảnh vào {@code dir}; trả về tên file do server sinh. */
    static String storeImage(MultipartFile file, Path dir) {
        if (file == null || file.isEmpty()) {
            throw new AppException(ErrorCode.PHOTO_REQUIRED);
        }
        String ext = detectExtension(file);
        if (ext == null || !decodesCleanly(file, ext)) {
            throw new AppException(ErrorCode.INVALID_FILE_TYPE);
        }
        String name = UUID.randomUUID() + ext;               // bỏ hẳn originalFilename
        Path target = dir.resolve(name).normalize();
        if (!target.startsWith(dir)) {
            throw new AppException(ErrorCode.INVALID_FILE_TYPE);
        }
        try (InputStream in = file.getInputStream()) {
            Files.copy(in, target);
        } catch (IOException ex) {
            throw new UncheckedIOException("Không lưu được tệp " + name, ex);
        }
        return name;
    }

    /** Định dạng theo NỘI DUNG (magic bytes), không theo đuôi/Content-Type client gửi. */
    static String detectExtension(MultipartFile file) {
        try (InputStream in = file.getInputStream()) {
            byte[] h = in.readNBytes(8);
            if (h.length >= 3 && (h[0] & 0xFF) == 0xFF && (h[1] & 0xFF) == 0xD8 && (h[2] & 0xFF) == 0xFF) {
                return ".jpg";
            }
            if (h.length >= 8 && (h[0] & 0xFF) == 0x89 && h[1] == 'P' && h[2] == 'N' && h[3] == 'G'
                    && h[4] == 0x0D && h[5] == 0x0A && h[6] == 0x1A && h[7] == 0x0A) {
                return ".png";
            }
            return null;
        } catch (IOException e) {
            return null;
        }
    }

    /**
     * Magic bytes chỉ xác nhận vài byte đầu: file cụt/hỏng có header đúng vẫn lọt. Giải mã thật bằng ImageIO:
     * đọc kích thước từ header TRƯỚC (chặn ảnh khai báo 100000×100000 mà không cấp phát gì) và coi mọi CẢNH BÁO
     * giải mã là lỗi (JPEG cụt chỉ phát cảnh báo "Premature end of JPEG file" chứ không ném exception).
     */
    static boolean decodesCleanly(MultipartFile file, String ext) {
        // Đóng CẢ stream gốc: ImageInputStream không đóng InputStream bên dưới → giữ handle file tạm (Windows không xóa được)
        try (InputStream raw = file.getInputStream(); ImageInputStream in = ImageIO.createImageInputStream(raw)) {
            Iterator<ImageReader> it = ImageIO.getImageReadersByFormatName(".png".equals(ext) ? "png" : "jpeg");
            if (in == null || !it.hasNext()) {
                return false;
            }
            ImageReader r = it.next();
            boolean[] warned = {false};
            try {
                r.setInput(in, true, true);
                r.addIIOReadWarningListener((src, msg) -> warned[0] = true);
                long px = (long) r.getWidth(0) * r.getHeight(0);
                if (px <= 0 || px > MAX_PIXELS) {
                    return false;
                }
                return r.read(0) != null && !warned[0];
            } finally {
                r.dispose();
            }
        } catch (IOException | RuntimeException e) {
            return false;
        }
    }
}
