package com.eventqr.backend.service;

import com.eventqr.backend.entity.AuditLog;
import com.eventqr.backend.entity.User;
import com.eventqr.backend.entity.enums.AuditAction;
import com.eventqr.backend.repository.AuditLogRepository;
import jakarta.annotation.PreDestroy;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.time.LocalDateTime;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/**
 * Ghi nhật ký truy vết – KHÔNG BAO GIỜ làm hỏng nghiệp vụ:
 * <ul>
 *   <li><b>Thất bại</b> ghi ngay, độc lập với transaction nghiệp vụ → vẫn còn log khi transaction đó rollback.</li>
 *   <li><b>Thành công</b> ghi SAU KHI COMMIT → không có log "thành công" cho thao tác đã rollback.</li>
 *   <li>File {@code audit.log} ghi đồng bộ (luôn có). Bản ghi DB đi qua MỘT luồng ghi riêng với hàng đợi giới
 *       hạn: luồng request đang giữ kết nối không bao giờ phải chờ kết nối thứ hai từ pool, và audit dùng tối đa
 *       một kết nối. Hàng đợi đầy → bỏ bản ghi DB (nội dung đã có trong file), không chặn request.</li>
 *   <li>Mọi lỗi khi ghi đều bị nuốt (chỉ ghi ra log ứng dụng).</li>
 * </ul>
 */
@Service
public class AuditService {
    public static final String SUCCESS = "SUCCESS";
    public static final String FAILURE = "FAILURE";

    private static final Logger AUDIT = LoggerFactory.getLogger("AUDIT");
    private static final Logger LOG = LoggerFactory.getLogger(AuditService.class);

    private final AuditLogRepository repo;
    private final TransactionTemplate tx;
    private final ThreadPoolExecutor writer = new ThreadPoolExecutor(1, 1, 0, TimeUnit.MILLISECONDS,
            new ArrayBlockingQueue<>(10_000), r -> {
        Thread t = new Thread(r, "audit-writer");
        t.setDaemon(true);
        return t;
    });

    public AuditService(AuditLogRepository repo, PlatformTransactionManager tm) {
        this.repo = repo;
        this.tx = new TransactionTemplate(tm);   // luồng ghi không có transaction nào khác → giao dịch riêng
    }

    @PreDestroy
    void shutdown() throws InterruptedException {
        writer.shutdown();                         // ghi nốt hàng đợi khi tắt app
        writer.awaitTermination(5, TimeUnit.SECONDS);
    }

    public void success(AuditAction a, User actor, String targetType, Long targetId, String details) {
        AuditLog e = build(a, SUCCESS, actor, null, targetType, targetId, null, details);
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    persist(e);
                }
            });
        } else {
            persist(e);
        }
    }

    public void failure(AuditAction a, User actor, String emailIfNoActor, String targetType, Long targetId,
                        String errorCode, String details) {
        persist(build(a, FAILURE, actor, emailIfNoActor, targetType, targetId, errorCode, details));
    }

    private AuditLog build(AuditAction a, String result, User actor, String email, String tType, Long tId,
                           String code, String details) {
        HttpServletRequest req = currentRequest();
        return AuditLog.builder()
                .action(a).result(result)
                .actorId(actor != null ? actor.getId() : null)
                .actorEmail(clean(actor != null ? actor.getEmail() : email, 150))
                .targetType(clean(tType, 30)).targetId(tId).errorCode(clean(code, 50))
                .details(clean(details, 1000))
                .ip(req != null ? clean(req.getRemoteAddr(), 45) : null)
                .userAgent(req != null ? clean(req.getHeader("User-Agent"), 255) : null)
                .createdAt(LocalDateTime.now())    // thời điểm SỰ KIỆN, không phải lúc luồng ghi lưu
                .build();
    }

    private void persist(AuditLog e) {
        try {
            AUDIT.info("action={} result={} actorId={} actor={} target={}:{} code={} ip={} ua={} details={}",
                    e.getAction(), e.getResult(), e.getActorId(), e.getActorEmail(), e.getTargetType(),
                    e.getTargetId(), e.getErrorCode(), e.getIp(), e.getUserAgent(), e.getDetails());
            writer.execute(() -> {
                try {
                    tx.executeWithoutResult(s -> repo.save(e));
                } catch (Exception ex) {
                    LOG.error("audit_db_write_failed action={}", e.getAction(), ex);
                }
            });
        } catch (RejectedExecutionException ex) {
            LOG.error("audit_db_queue_full action={}", e.getAction());    // nội dung đã nằm trong audit.log
        } catch (Exception ex) {
            LOG.error("audit_failed action={}", e.getAction(), ex);
        }
    }

    /** Chống log injection (ký tự điều khiển như xuống dòng giả mạo) + cắt độ dài. */
    static String clean(String s, int max) {
        if (s == null) return null;
        String v = s.replaceAll("\\p{Cntrl}", "_");
        return v.length() > max ? v.substring(0, max) : v;
    }

    private static HttpServletRequest currentRequest() {
        return RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes sra
                ? sra.getRequest() : null;
    }
}
