package com.eventqr.backend.service;

import com.eventqr.backend.exception.AppException;
import com.eventqr.backend.exception.ErrorCode;

import java.nio.charset.StandardCharsets;
import java.util.regex.Pattern;

/**
 * Chính sách cho MẬT KHẨU TẠO MỚI (đăng ký, admin tạo user, đổi mật khẩu). Không áp cho đăng nhập: tài khoản cũ
 * vẫn đăng nhập được bằng mật khẩu đặt theo quy tắc cũ.
 */
public final class PasswordPolicy {
    /** 8–72 ký tự, có ít nhất một chữ cái và một chữ số. */
    public static final String REGEX = "^(?=.*[A-Za-z])(?=.*\\d).{8,72}$";
    public static final String MESSAGE = "Mật khẩu phải từ 8–72 ký tự, gồm cả chữ và số";
    /** BCrypt chỉ dùng 72 BYTE đầu (UTF-8): phần dư bị bỏ qua âm thầm. Tiếng Việt có dấu 2–3 byte/ký tự. */
    public static final int BCRYPT_MAX_BYTES = 72;

    private static final Pattern COMPILED = Pattern.compile(REGEX);

    private PasswordPolicy() {
    }

    public static boolean isAcceptable(String password) {
        return password != null
                && COMPILED.matcher(password).matches()
                && password.getBytes(StandardCharsets.UTF_8).length <= BCRYPT_MAX_BYTES;
    }

    /** Ném WEAK_PASSWORD nếu mật khẩu mới không đạt chính sách (gồm giới hạn 72 byte của BCrypt). */
    public static void validateNew(String password) {
        if (!isAcceptable(password)) {
            throw new AppException(ErrorCode.WEAK_PASSWORD);
        }
    }
}
