package com.eventqr.backend.service;

import org.springframework.stereotype.Component;

import java.security.SecureRandom;
import java.time.Year;
import java.util.Base64;

/** Mã vé ngẫu nhiên đủ mạnh (60 bit, Crockford Base32 – không có I/L/O/U dễ nhầm) + bí mật QR động của từng vé. */
@Component
public class TicketCodeGenerator {
    static final char[] ALPHABET = "0123456789ABCDEFGHJKMNPQRSTVWXYZ".toCharArray();
    /** Mã vé kiểu CŨ (5 ký tự hex từ UUID, ~20 bit – đoán được): chỉ migration dùng để nhận diện. */
    public static final String LEGACY_CODE_REGEX = "EVT-\\d{4}-[0-9A-F]{5}";

    private final SecureRandom random = new SecureRandom();

    /** Ví dụ: EVT-2026-K7QM-4XRT-9BZD (12 ký tự ngẫu nhiên × 5 bit = 60 bit). */
    public String newTicketCode() {
        StringBuilder sb = new StringBuilder("EVT-").append(Year.now().getValue()).append('-');
        for (int i = 0; i < 12; i++) {
            if (i > 0 && i % 4 == 0) sb.append('-');
            sb.append(ALPHABET[random.nextInt(ALPHABET.length)]);
        }
        return sb.toString();
    }

    /** Bí mật riêng của từng vé để ký QR động (32 byte, base64url không padding = 43 ký tự). */
    public String newQrSecret() {
        byte[] b = new byte[32];
        random.nextBytes(b);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(b);
    }
}
