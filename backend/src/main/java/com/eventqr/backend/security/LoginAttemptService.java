package com.eventqr.backend.security;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Giới hạn số lần xác thực mật khẩu sai, không cần thư viện ngoài (bộ đếm trong RAM – phù hợp 1 instance;
 * nhiều instance thì chuyển sang Redis/Bucket4j).
 *
 * <ul>
 *   <li>5 lần sai / cặp email+IP / 15 phút – khóa theo CẶP (không theo email đơn thuần) để kẻ xấu không thể cố
 *       tình khóa tài khoản người khác từ IP của mình.</li>
 *   <li>30 lần sai / IP / 15 phút – chặn dò nhiều tài khoản từ một IP.</li>
 *   <li>Mỗi request ĐẶT CHỖ nguyên tử TRƯỚC khi chạy BCrypt: N request song song cùng email+IP không thể cùng
 *       lọt qua bước kiểm tra.</li>
 * </ul>
 */
@Component
public class LoginAttemptService {
    static final int MAX_PER_ACCOUNT_IP = 5;
    static final int MAX_PER_IP = 30;
    static final Duration WINDOW = Duration.ofMinutes(15);

    /** Một lần thử. pending = BCrypt đang chạy; xong mà sai → pending=false nhưng vẫn được đếm. */
    static final class Attempt {
        final Instant at = Instant.now();
        boolean pending = true;
    }

    /** Suất đã đặt của MỘT request – trả về cho người gọi để tất toán đúng suất đó. */
    public record Reservation(String accountKey, String ipKey, Attempt attempt) {
    }

    private final Map<String, Deque<Attempt>> attempts = new HashMap<>();   // mọi truy cập đều trong synchronized

    /** Đặt chỗ một lần thử; {@code empty} → đã vượt hạn mức, trả 429. */
    public synchronized Optional<Reservation> tryAcquire(String email, String ip) {
        String a = "A:" + email + "|" + ip;
        String i = "I:" + ip;
        if (count(a) >= MAX_PER_ACCOUNT_IP || count(i) >= MAX_PER_IP) {
            return Optional.empty();
        }
        Attempt t = new Attempt();
        queue(a).addLast(t);
        queue(i).addLast(t);                                    // CÙNG đối tượng ở cả hai hàng đợi
        return Optional.of(new Reservation(a, i, t));
    }

    /** Sai mật khẩu / tài khoản khóa / lỗi khác: suất được giữ lại như một lần sai. */
    public synchronized void onFailure(Reservation r) {
        r.attempt().pending = false;
    }

    /**
     * Đăng nhập đúng: hoàn lại CHÍNH suất của request này (so theo đối tượng – không pollLast, vì có thể là suất
     * của request khác) và xóa các lần sai ĐÃ XONG của cặp email+IP. Các lần thử khác còn đang chạy BCrypt vẫn
     * được giữ, nên một lần đăng nhập đúng xen giữa không mở thêm chỗ cho chúng.
     */
    public synchronized void onSuccess(Reservation r) {
        Deque<Attempt> ip = attempts.get(r.ipKey());
        if (ip != null) ip.removeIf(x -> x == r.attempt());
        Deque<Attempt> acc = attempts.get(r.accountKey());
        if (acc != null) acc.removeIf(x -> x == r.attempt() || !x.pending);
    }

    private Deque<Attempt> queue(String k) {
        return attempts.computeIfAbsent(k, x -> new ArrayDeque<>());
    }

    private int count(String k) {
        Deque<Attempt> q = attempts.get(k);
        if (q == null) return 0;
        Instant limit = Instant.now().minus(WINDOW);
        while (!q.isEmpty() && q.peekFirst().at.isBefore(limit)) q.pollFirst();
        return q.size();
    }

    /** Cùng khóa với tryAcquire/onSuccess/onFailure: không thể xóa một hàng đợi vừa được đặt chỗ vào. */
    @Scheduled(fixedRate = 600_000)
    public synchronized void cleanup() {
        attempts.keySet().removeIf(k -> count(k) == 0);
    }

    synchronized int trackedKeys() {
        return attempts.size();
    }
}
