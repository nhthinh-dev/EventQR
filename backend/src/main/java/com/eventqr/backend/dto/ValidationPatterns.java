package com.eventqr.backend.dto;

/** Mẫu kiểm tra đầu vào dùng chung cho nhiều DTO. */
public final class ValidationPatterns {
    /** Rỗng (không nhập) hoặc số Việt Nam: +84/0 + 9–10 chữ số. */
    public static final String PHONE = "^$|^(\\+84|0)\\d{9,10}$";
    public static final String PHONE_MESSAGE = "Số điện thoại không hợp lệ";
    /** Mã vé tĩnh (EVT-...) hoặc nội dung QR động (EQR1.<mã>.<cửa sổ>.<chữ ký base64url>). */
    public static final String TICKET_CODE = "^[A-Za-z0-9._-]+$";
    public static final int TICKET_CODE_MAX = 200;

    private ValidationPatterns() {
    }
}
