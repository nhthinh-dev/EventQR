package com.eventqr.backend;

import com.eventqr.backend.entity.AuditLog;
import com.eventqr.backend.entity.User;
import com.eventqr.backend.entity.enums.AuditAction;
import com.eventqr.backend.repository.AuditLogRepository;
import com.eventqr.backend.service.AuditService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Phase 2 – đăng nhập, đặt vé, check-in, từ chối truy cập đều được ghi vào bảng audit_logs và logs/audit.log. */
class AuditLogTest extends RegressionTestSupport {

    @Autowired AuditLogRepository auditRepo;
    @Autowired AuditService auditService;
    @Autowired PlatformTransactionManager tm;

    private List<AuditLog> awaitLogs(AuditAction a, String email) {
        return await().atMost(Duration.ofSeconds(10))
                .until(() -> auditRepo.findByActionAndActorEmail(a, email), l -> !l.isEmpty());
    }

    @Test
    void failedLoginIsLoggedToDatabaseAndFileWithoutPasswordAndInjection() throws Exception {
        String email = uniqueEmail("audit");
        String secret = "Sai-" + UUID.randomUUID();
        // Header chứa CR/LF bị tường lửa của Spring Security chặn → 400 (không phải 500)
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .header("User-Agent", "evil\r\n2026-01-01 action=LOGIN_SUCCESS")
                        .content(json(Map.of("email", email, "password", secret))))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .header("User-Agent", "evil-agent")
                        .content(json(Map.of("email", email, "password", secret))))
                .andExpect(status().isUnauthorized());

        AuditLog log = awaitLogs(AuditAction.LOGIN_FAILED, email).get(0);
        assertThat(log.getResult()).isEqualTo("FAILURE");
        assertThat(log.getErrorCode()).isEqualTo("INVALID_CREDENTIALS");
        assertThat(log.getIp()).isNotBlank();
        assertThat(log.getUserAgent()).isEqualTo("evil-agent");
        assertThat(log.getCreatedAt()).isNotNull();

        String file = Files.readString(Path.of("target/test-logs/audit.log"), StandardCharsets.UTF_8);
        assertThat(file).contains("action=LOGIN_FAILED").contains(email).doesNotContain(secret);
        assertThat(file.lines().filter(l -> l.startsWith("2026-01-01 action=LOGIN_SUCCESS"))).isEmpty();
    }

    /** Lớp phòng thủ thứ hai (dữ liệu không đi qua header, vd. chi tiết nghiệp vụ): ký tự điều khiển bị thay. */
    @Test
    void auditFieldsAreSanitized() {
        String email = uniqueEmail("inj");
        auditService.failure(AuditAction.CHECKIN_FAILED, null, email, "EVENT", 1L, "X",
                "code=A\r\n2026-01-01 action=CHECKIN_SUCCESS\t" + "z".repeat(2000));
        AuditLog log = awaitLogs(AuditAction.CHECKIN_FAILED, email).get(0);
        assertThat(log.getDetails()).doesNotContain("\n").doesNotContain("\r").doesNotContain("\t").hasSize(1000);
    }

    @Test
    void bookingCheckInAndDeniedAccessAreLogged() throws Exception {
        String admin = adminToken();
        String userEmail = uniqueEmail("audit-u");
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("name", "A", "email", userEmail, "password", STRONG_PASSWORD))))
                .andExpect(status().isCreated());
        String user = login(userEmail, STRONG_PASSWORD);
        String org = newOrganizerToken(admin);
        LocalDateTime start = LocalDateTime.now().plusHours(1);
        long eventId = createEvent(admin, start, start.plusHours(2), 5);

        String code = book(user, eventId).get("ticketCode").asText();
        mvc.perform(auth(post("/api/events/999999/book"), user)).andExpect(status().isNotFound());
        mvc.perform(auth(post("/api/check-ins"), org).contentType(MediaType.APPLICATION_JSON)
                .content(json(Map.of("ticketCode", code, "eventId", eventId)))).andExpect(status().isOk());
        mvc.perform(auth(get("/api/admin/users"), user)).andExpect(status().isForbidden());

        assertThat(awaitLogs(AuditAction.REGISTER, userEmail)).hasSize(1);
        assertThat(awaitLogs(AuditAction.LOGIN_SUCCESS, userEmail)).isNotEmpty();
        assertThat(awaitLogs(AuditAction.BOOKING_CREATED, userEmail).get(0).getTargetId()).isEqualTo(eventId);
        assertThat(awaitLogs(AuditAction.BOOKING_FAILED, userEmail).get(0).getErrorCode()).isEqualTo("EVENT_NOT_FOUND");
        AuditLog denied = awaitLogs(AuditAction.ACCESS_DENIED, userEmail).get(0);
        assertThat(denied.getDetails()).isEqualTo("GET /api/admin/users");
        await().atMost(Duration.ofSeconds(10)).until(() -> auditRepo.findAll().stream()
                .anyMatch(l -> l.getAction() == AuditAction.CHECKIN_SUCCESS && l.getDetails() != null));
    }

    @Test
    void adminCanBrowseAuditLogsButOthersCannot() throws Exception {
        String email = uniqueEmail("browse");
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(json(Map.of("email", email, "password", "x")))).andExpect(status().isUnauthorized());
        awaitLogs(AuditAction.LOGIN_FAILED, email);

        mvc.perform(auth(get("/api/admin/audit-logs").param("action", "LOGIN_FAILED").param("size", "500"), adminToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].action").value("LOGIN_FAILED"))
                .andExpect(jsonPath("$.size").value(100));
        mvc.perform(auth(get("/api/admin/audit-logs").param("action", "KHONG_CO"), adminToken()))
                .andExpect(status().isBadRequest());
        mvc.perform(auth(get("/api/admin/audit-logs"), newUserToken())).andExpect(status().isForbidden());
    }

    /** "Thành công" chỉ được ghi SAU KHI COMMIT: giao dịch rollback → không có bản ghi thành công. */
    @Test
    void successIsWrittenOnlyAfterCommit() {
        User actor = User.builder().id(-1L).email(uniqueEmail("tx")).build();
        TransactionTemplate t = new TransactionTemplate(tm);
        t.executeWithoutResult(s -> {
            auditService.success(AuditAction.EVENT_UPDATED, actor, "EVENT", 1L, "rollback");
            s.setRollbackOnly();
        });
        t.executeWithoutResult(s -> auditService.success(AuditAction.EVENT_CREATED, actor, "EVENT", 2L, "commit"));

        assertThat(awaitLogs(AuditAction.EVENT_CREATED, actor.getEmail())).hasSize(1);
        assertThat(auditRepo.findByActionAndActorEmail(AuditAction.EVENT_UPDATED, actor.getEmail())).isEmpty();
    }
}
