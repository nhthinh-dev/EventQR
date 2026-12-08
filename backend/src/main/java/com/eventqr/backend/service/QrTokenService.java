package com.eventqr.backend.service;

import com.eventqr.backend.entity.Ticket;
import com.eventqr.backend.exception.AppException;
import com.eventqr.backend.exception.ErrorCode;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Clock;
import java.util.Arrays;
import java.util.Base64;
import java.util.Locale;

/**
 * QR động chống dùng lại ảnh chụp màn hình: {@code EQR1.<ticketCode>.<window>.<sig>} với
 * {@code window = floor(epochSeconds / 30)}, {@code sig = base64url(HMAC-SHA256(qrSecret, code + "." + window))[0..16]}.
 * App tự sinh trên máy (giống TOTP) nên vẫn hiển thị được khi mạng ở cổng yếu.
 */
@Service
public class QrTokenService {
    public static final String PREFIX = "EQR1.";
    /** Hằng số GIAO THỨC – phải trùng {@code kQrStepSeconds} bên Flutter; KHÔNG cấu hình được (lệch nhau → QR_EXPIRED). */
    public static final long STEP_SECONDS = 30;

    private final long maxPast;
    private final long maxFuture;
    private final boolean allowManual;
    private final Clock clock;

    @Autowired
    public QrTokenService(@Value("${app.qr.max-past-steps:6}") long maxPast,
                          @Value("${app.qr.max-future-steps:2}") long maxFuture,
                          @Value("${app.checkin.allow-manual-code:true}") boolean allowManual) {
        this(maxPast, maxFuture, allowManual, Clock.systemUTC());
    }

    QrTokenService(long maxPast, long maxFuture, boolean allowManual, Clock clock) {
        this.maxPast = maxPast;
        this.maxFuture = maxFuture;
        this.allowManual = allowManual;
        this.clock = clock;
    }

    /** manual = mã nhập tay / QR tĩnh của app cũ. */
    public record Parsed(String ticketCode, boolean manual, long window, String signature) {}

    public Parsed parse(String raw) {
        String v = raw == null ? "" : raw.trim();
        if (v.isEmpty()) throw new AppException(ErrorCode.QR_INVALID);
        if (v.startsWith(PREFIX)) {
            String[] p = v.split("\\.", -1);
            if (p.length != 4 || p[1].isEmpty() || p[3].isEmpty()) throw new AppException(ErrorCode.QR_INVALID);
            long window;
            try {
                window = Long.parseLong(p[2]);
            } catch (NumberFormatException e) {
                throw new AppException(ErrorCode.QR_INVALID);
            }
            return new Parsed(p[1], false, window, p[3]);
        }
        if (!allowManual) throw new AppException(ErrorCode.QR_INVALID);
        return new Parsed(v.toUpperCase(Locale.ROOT), true, 0, null);
    }

    public void verify(Parsed parsed, Ticket ticket) {
        if (parsed.manual()) {
            // Mã tĩnh chỉ là đường tương thích cho vé CŨ chưa có qr_secret. Vé đã nâng cấp phải quét QR động: mã
            // tĩnh nằm sẵn trong QR động, nếu chấp nhận nó thì QR hết hạn / ảnh chụp màn hình vẫn dùng được.
            if (ticket.getQrSecret() != null) throw new AppException(ErrorCode.QR_INVALID);
            return;
        }
        if (ticket.getQrSecret() == null) throw new AppException(ErrorCode.QR_INVALID);
        String expected = sign(ticket.getQrSecret(), ticket.getTicketCode(), parsed.window());
        if (!MessageDigest.isEqual(expected.getBytes(StandardCharsets.US_ASCII),
                parsed.signature().getBytes(StandardCharsets.US_ASCII))) {
            throw new AppException(ErrorCode.QR_INVALID);
        }
        long now = clock.instant().getEpochSecond() / STEP_SECONDS;
        if (parsed.window() < now - maxPast || parsed.window() > now + maxFuture) {
            throw new AppException(ErrorCode.QR_EXPIRED);
        }
    }

    /** Dựng chuỗi QR (app Flutter làm y hệt; dùng trong test). */
    public static String payload(String code, String secretB64, long epochSeconds) {
        long window = Math.floorDiv(epochSeconds, STEP_SECONDS);
        return PREFIX + code + "." + window + "." + sign(secretB64, code, window);
    }

    static String sign(String secretB64, String code, long window) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(Base64.getUrlDecoder().decode(secretB64), "HmacSHA256"));
            byte[] full = mac.doFinal((code + "." + window).getBytes(StandardCharsets.UTF_8));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(Arrays.copyOf(full, 16));
        } catch (GeneralSecurityException | IllegalArgumentException e) {
            throw new IllegalStateException("Không ký được QR", e);
        }
    }
}
