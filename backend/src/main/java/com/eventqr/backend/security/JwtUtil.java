package com.eventqr.backend.security;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Date;
import java.util.HexFormat;
import java.util.Set;

@Component
public class JwtUtil {
    /** HS256 yêu cầu khóa tối thiểu 256 bit. */
    static final int MIN_SECRET_BYTES = 32;

    /**
     * SHA-256 (hex) của các khóa ký đã từng công khai trong repo / lịch sử git: khóa cũ trong
     * application.properties, chuỗi mẫu trong secrets.example.properties, khóa test cũ.
     * Ai có repo đều ký được token hợp lệ bằng các khóa này → luôn từ chối, buộc sinh khóa mới.
     */
    static final Set<String> PUBLISHED_SECRET_SHA256 = Set.of(
            "31b808f9fe9e9f5d7211fb20e875a2a3338d773ae8dceb243541e0e69ac596f1",
            "39d7267a8e745030a627fac9d0a1cc21867e6b63d46036509bb37b928bd753cf",
            "73bdd008af9807b94271fe53bca8ed247324f4548764686060825c9127c8265a");

    private final SecretKey signingKey;
    private final long jwtExpirationMs;

    public JwtUtil(@Value("${app.jwt.secret:}") String jwtSecret,
                   @Value("${app.jwt.expiration-ms}") long jwtExpirationMs) {
        // Kiểm tra ngay khi khởi động: thiếu/yếu secret thì app dừng với thông báo rõ ràng,
        // thay vì khởi động được rồi trả 500 ở lần đăng nhập đầu tiên.
        if (jwtSecret == null || jwtSecret.isBlank()
                || jwtSecret.getBytes(StandardCharsets.UTF_8).length < MIN_SECRET_BYTES) {
            throw new IllegalStateException("app.jwt.secret (JWT_SECRET) phải được cấu hình và dài tối thiểu "
                    + MIN_SECRET_BYTES + " byte. Sinh bằng: openssl rand -base64 48");
        }
        if (PUBLISHED_SECRET_SHA256.contains(sha256Hex(jwtSecret.trim()))) {
            throw new IllegalStateException("app.jwt.secret (JWT_SECRET) đang dùng một khóa đã công khai trong repo. "
                    + "Sinh khóa mới bằng: openssl rand -base64 48 (mọi token cũ sẽ hết hiệu lực).");
        }
        if (jwtExpirationMs <= 0) {
            throw new IllegalStateException("app.jwt.expiration-ms phải > 0");
        }
        this.signingKey = Keys.hmacShaKeyFor(jwtSecret.getBytes(StandardCharsets.UTF_8));
        this.jwtExpirationMs = jwtExpirationMs;
    }

    private static String sha256Hex(String value) {
        try {
            return HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private SecretKey getSigningKey() {
        return signingKey;
    }

    public String generateToken(CustomUserDetails userDetails) {
        return Jwts.builder()
                .subject(userDetails.getUsername())
                .claim("userId", userDetails.getUser().getId())
                .claim("role", userDetails.getUser().getRole().name())
                .issuedAt(new Date())
                .expiration(new Date((new Date()).getTime() + jwtExpirationMs))
                .signWith(getSigningKey())
                .compact();
    }

    public String getEmailFromToken(String token) {
        return Jwts.parser().verifyWith(getSigningKey()).build().parseSignedClaims(token).getPayload().getSubject();
    }

    public boolean validateToken(String token) {
        try {
            Jwts.parser().verifyWith(getSigningKey()).build().parseSignedClaims(token);
            return true;
        } catch (Exception e) {
            return false;
        }
    }
}
