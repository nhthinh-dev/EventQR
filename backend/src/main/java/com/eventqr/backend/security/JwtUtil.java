package com.eventqr.backend.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtParser;
import io.jsonwebtoken.Jwts;
import com.eventqr.backend.config.LiteralPropertyReader;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.Base64;
import java.util.Date;
import java.util.HexFormat;
import java.util.Set;

@Component
public class JwtUtil {
    /** HS256 yêu cầu khóa tối thiểu 256 bit. */
    static final int MIN_SECRET_BYTES = 32;
    /** Thời hạn token tối thiểu (ms). */
    static final long MIN_EXPIRATION_MS = 60_000L;

    /**
     * SHA-256 (hex) của các khóa ký đã từng công khai trong repo / lịch sử git: khóa cũ trong
     * application.properties, chuỗi mẫu trong secrets.example.properties, khóa test cũ.
     * Ai có repo đều ký được token hợp lệ bằng các khóa này → luôn từ chối, buộc sinh khóa mới.
     */
    static final Set<String> PUBLISHED_SECRET_SHA256 = Set.of(
            "31b808f9fe9e9f5d7211fb20e875a2a3338d773ae8dceb243541e0e69ac596f1",
            "39d7267a8e745030a627fac9d0a1cc21867e6b63d46036509bb37b928bd753cf",
            "73bdd008af9807b94271fe53bca8ed247324f4548764686060825c9127c8265a");

    /** Claim chứa dấu vân tay mật khẩu: đổi/xoay mật khẩu ⇒ mọi token phát hành trước đó mất hiệu lực. */
    static final String PASSWORD_STAMP_CLAIM = "pst";
    /** Claim phiên bản phiên (users.token_version): đăng xuất / khóa / đổi mật khẩu ⇒ token cũ mất hiệu lực. */
    static final String TOKEN_VERSION_CLAIM = "tv";
    /** Token chỉ hợp lệ khi do chính API này phát hành. */
    static final String ISSUER = "eventqr-api";

    private final SecretKey signingKey;
    /** Parser bất biến, dùng lại cho mọi request. */
    private final JwtParser parser;
    private final long jwtExpirationMs;

    /**
     * Spring dùng constructor này: JWT_SECRET được đọc NGUYÊN VĂN (không qua @Value – @Value sẽ đánh giá
     * {@code #{...}} và thay {@code ${...}} trong khóa, làm khóa ký thực tế khác khóa người vận hành đặt).
     */
    @Autowired
    public JwtUtil(ConfigurableEnvironment environment,
                   @Value("${app.jwt.expiration-ms}") long jwtExpirationMs) {
        this(LiteralPropertyReader.read(environment, "app.jwt.secret"), jwtExpirationMs);
    }

    public JwtUtil(String jwtSecret, long jwtExpirationMs) {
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
        // JWT lưu exp theo GIÂY: thời hạn quá ngắn có thể phát hành token đã hết hạn ngay khi trả về.
        if (jwtExpirationMs < MIN_EXPIRATION_MS) {
            throw new IllegalStateException("app.jwt.expiration-ms (JWT_EXPIRATION_MS) phải >= " + MIN_EXPIRATION_MS
                    + " (1 phút).");
        }
        this.signingKey = Keys.hmacShaKeyFor(jwtSecret.getBytes(StandardCharsets.UTF_8));
        this.parser = Jwts.parser().verifyWith(signingKey).requireIssuer(ISSUER).build();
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
        Integer tv = userDetails.getUser().getTokenVersion();
        return Jwts.builder()
                .issuer(ISSUER)
                .subject(userDetails.getUsername())
                .claim("userId", userDetails.getUser().getId())
                .claim("role", userDetails.getUser().getRole().name())
                .claim(PASSWORD_STAMP_CLAIM, passwordStamp(userDetails.getPassword()))
                .claim(TOKEN_VERSION_CLAIM, tv == null ? 0 : tv)
                .issuedAt(new Date())
                .expiration(new Date((new Date()).getTime() + jwtExpirationMs))
                .signWith(getSigningKey())
                .compact();
    }

    /**
     * Xác minh chữ ký và hạn của token MỘT lần, trả về claims; {@code null} nếu token không hợp lệ.
     * Filter dùng lại kết quả này cho subject và dấu vân tay mật khẩu, không parse lại.
     */
    public Claims parseVerifiedClaims(String token) {
        try {
            return parser.parseSignedClaims(token).getPayload();
        } catch (Exception e) {
            return null;
        }
    }

    public String getEmailFromToken(String token) {
        return parser.parseSignedClaims(token).getPayload().getSubject();
    }

    /**
     * Token chỉ còn hiệu lực khi được phát hành cho đúng hash mật khẩu hiện tại của tài khoản.
     * Token thiếu claim (phát hành trước khi có cơ chế này) bị coi là không hợp lệ → đăng nhập lại một lần.
     * Nhận claims ĐÃ xác minh (từ {@link #parseVerifiedClaims}) nên không kiểm tra chữ ký lần nữa.
     */
    public boolean isPasswordStampValid(Claims verifiedClaims, String currentPasswordHash) {
        if (verifiedClaims == null || currentPasswordHash == null) {
            return false;
        }
        Object stamp = verifiedClaims.get(PASSWORD_STAMP_CLAIM);
        return stamp instanceof String s
                && MessageDigest.isEqual(s.getBytes(StandardCharsets.UTF_8),
                passwordStamp(currentPasswordHash).getBytes(StandardCharsets.UTF_8));
    }

    /** Token phải mang claim "tv" trùng token_version hiện tại (thiếu claim → token cũ trước Phase 3 → từ chối). */
    public boolean isTokenVersionValid(Claims verifiedClaims, Integer currentTokenVersion) {
        if (verifiedClaims == null || currentTokenVersion == null) {
            return false;
        }
        Object tv = verifiedClaims.get(TOKEN_VERSION_CLAIM);
        return tv instanceof Number n && n.longValue() == currentTokenVersion.longValue();
    }

    /** Tiện cho test/công cụ: xác minh token rồi kiểm tra dấu vân tay. */
    public boolean isPasswordStampValid(String token, String currentPasswordHash) {
        return isPasswordStampValid(parseVerifiedClaims(token), currentPasswordHash);
    }

    /** HMAC (khóa ký) của hash mật khẩu, cắt 128 bit – không để lộ hash BCrypt trong token (JWT đọc được). */
    String passwordStamp(String passwordHash) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(signingKey.getEncoded(), "HmacSHA256"));
            byte[] digest = mac.doFinal(("password-stamp:" + passwordHash).getBytes(StandardCharsets.UTF_8));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(Arrays.copyOf(digest, 16));
        } catch (Exception e) {
            throw new IllegalStateException("Không tạo được dấu vân tay mật khẩu", e);
        }
    }

    public boolean validateToken(String token) {
        return parseVerifiedClaims(token) != null;
    }
}
