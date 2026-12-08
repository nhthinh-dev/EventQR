package com.eventqr.backend;

import com.eventqr.backend.component.TicketHardeningMigration;
import com.eventqr.backend.entity.Ticket;
import com.eventqr.backend.entity.enums.BookingStatus;
import com.eventqr.backend.entity.enums.TicketStatus;
import com.eventqr.backend.repository.CheckInRepository;
import com.eventqr.backend.repository.TicketRepository;
import com.eventqr.backend.service.BookingService;
import com.eventqr.backend.service.QrTokenService;
import com.eventqr.backend.service.TicketCodeGenerator;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.AopTestUtils;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.support.TransactionTemplate;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.*;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Phase 5: mã vé mạnh, QR động chống replay, hủy mềm, đặt lại, chống double check-in và tranh chấp hủy/check-in. */
class TicketLifecycleTest extends RegressionTestSupport {

    @Autowired private BookingService bookingService;
    @Autowired private TicketRepository ticketRepository;
    @Autowired private CheckInRepository checkInRepository;
    @Autowired private TicketCodeGenerator codeGen;
    @Autowired private TransactionTemplate tx;

    private void issueSecrets(boolean on) {
        Object target = AopTestUtils.getTargetObject(bookingService);
        ReflectionTestUtils.setField(target, "issueSecrets", on);
    }

    @AfterEach
    void resetSecrets() {
        issueSecrets(false);
    }

    /** Sự kiện đang mở cửa check-in (bắt đầu sau 1 giờ) và vẫn hủy được (hạn hủy 0 giờ trước khi kết thúc). */
    private long liveEvent(String admin) throws Exception {
        LocalDateTime start = LocalDateTime.now().plusHours(1).withNano(0);
        Map<String, Object> req = new HashMap<>();
        req.put("title", "Su kien " + UUID.randomUUID().toString().substring(0, 6));
        req.put("location", "Ha Noi");
        req.put("startTime", start.toString());
        req.put("endTime", start.plusHours(3).toString());
        req.put("capacity", 10);
        req.put("cancelDeadlineHours", 0);
        MvcResult r = mvc.perform(auth(post("/api/events"), admin).contentType(MediaType.APPLICATION_JSON)
                .content(json(req))).andExpect(status().isCreated()).andReturn();
        return body(r).get("id").asLong();
    }

    private String qrNow(JsonNode ticket) {
        return QrTokenService.payload(ticket.get("ticketCode").asText(), ticket.get("qrSecret").asText(),
                Instant.now().getEpochSecond());
    }

    private org.springframework.test.web.servlet.ResultActions verify(String org, String raw, long eventId) throws Exception {
        return mvc.perform(auth(get("/api/tickets/verify").param("code", raw).param("eventId", String.valueOf(eventId)), org));
    }

    private org.springframework.test.web.servlet.ResultActions checkIn(String org, String raw, long eventId) throws Exception {
        return mvc.perform(auth(post("/api/check-ins"), org).contentType(MediaType.APPLICATION_JSON)
                .content(json(Map.of("ticketCode", raw, "eventId", eventId))));
    }

    private int cancelStatus(String user, long ticketId) throws Exception {
        return mvc.perform(auth(put("/api/tickets/" + ticketId + "/cancel"), user)).andReturn().getResponse().getStatus();
    }

    @Test
    void dynamicQrFlow() throws Exception {
        issueSecrets(true);
        String admin = adminToken();
        String org = newOrganizerToken(admin);
        String user = newUserToken();
        long eventId = liveEvent(admin);
        JsonNode t = book(user, eventId);
        String code = t.get("ticketCode").asText();
        assertThat(code).matches("EVT-\\d{4}-\\w{4}-\\w{4}-\\w{4}");
        assertThat(t.get("qrSecret").asText()).hasSize(43);
        // Chủ vé thấy secret ở mọi endpoint của mình
        mvc.perform(auth(get("/api/tickets/me"), user)).andExpect(jsonPath("$[0].qrSecret").value(t.get("qrSecret").asText()));
        mvc.perform(auth(get("/api/bookings/me"), user)).andExpect(jsonPath("$[0].qrSecret").isNotEmpty());

        // Nhập tay mã tĩnh của vé đã có secret → QR_INVALID (không né được QR động)
        verify(org, code, eventId).andExpect(status().isBadRequest()).andExpect(jsonPath("$.errorCode").value("QR_INVALID"));
        // Ảnh chụp cũ (> 3 phút) → QR_EXPIRED
        String old = QrTokenService.payload(code, t.get("qrSecret").asText(), Instant.now().getEpochSecond() - 4 * 60);
        verify(org, old, eventId).andExpect(status().isBadRequest()).andExpect(jsonPath("$.errorCode").value("QR_EXPIRED"));
        // Sửa 1 ký tự → QR_INVALID
        String fresh = qrNow(t);
        String tampered = fresh.substring(0, fresh.length() - 1) + (fresh.endsWith("A") ? "B" : "A");
        verify(org, tampered, eventId).andExpect(jsonPath("$.errorCode").value("QR_INVALID"));

        // QR mới: soát vé không lộ secret, check-in 1 lần duy nhất
        verify(org, fresh, eventId).andExpect(status().isOk())
                .andExpect(jsonPath("$.ticketCode").value(code))
                .andExpect(jsonPath("$.qrSecret").doesNotExist());
        checkIn(org, fresh, eventId).andExpect(status().isOk()).andExpect(jsonPath("$.ticketCode").value(code));
        checkIn(org, qrNow(t), eventId).andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode").value("TICKET_ALREADY_CHECKED_IN"));
        // Organizer / admin không bao giờ thấy secret
        mvc.perform(auth(get("/api/admin/events/" + eventId + "/check-ins"), admin))
                .andExpect(jsonPath("$..qrSecret").isEmpty());
        // Vé đã check-in thì không hủy được (trước đây: lỗi khóa ngoại → 500)
        mvc.perform(auth(put("/api/tickets/" + t.get("ticketId").asLong() + "/cancel"), user))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.errorCode").value("TICKET_CANNOT_CANCEL"));
    }

    @Test
    void softCancelKeepsHistoryAndRebookIssuesNewCode() throws Exception {
        issueSecrets(true);
        String admin = adminToken();
        String org = newOrganizerToken(admin);
        String user = newUserToken();
        long eventId = liveEvent(admin);
        JsonNode t = book(user, eventId);
        long ticketId = t.get("ticketId").asLong();
        String qrBeforeCancel = qrNow(t);

        assertThat(cancelStatus(user, ticketId)).isEqualTo(204);
        assertThat(cancelStatus(user, ticketId)).isEqualTo(204);           // hủy lần 2: không đổi gì
        mvc.perform(auth(get("/api/tickets/me"), user)).andExpect(jsonPath("$", hasSize(0)));
        mvc.perform(auth(get("/api/events/" + eventId), user)).andExpect(jsonPath("$.remainingSeats").value(10));
        // QR hiển thị trước khi hủy → TICKET_CANCELLED (không phải QR_INVALID)
        verify(org, qrBeforeCancel, eventId).andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode").value("TICKET_CANCELLED"));
        // Vẫn còn trong DB (truy vết), booking CANCELLED, secret đã xoay
        tx.executeWithoutResult(s -> {
            Ticket db = ticketRepository.findById(ticketId).orElseThrow();
            assertThat(db.getBooking().getStatus()).isEqualTo(BookingStatus.CANCELLED);
            assertThat(db.getQrSecret()).isNotEqualTo(t.get("qrSecret").asText());
        });
        // Sự kiện có lịch sử đặt vé (kể cả đã hủy) không xóa được
        mvc.perform(auth(delete("/api/events/" + eventId), admin)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode").value("EVENT_HAS_BOOKINGS"));

        // Đặt lại → cùng vé (UNIQUE user+event) nhưng mã MỚI, VALID; mã cũ hết tác dụng
        JsonNode again = book(user, eventId);
        assertThat(again.get("ticketId").asLong()).isEqualTo(ticketId);
        assertThat(again.get("ticketCode").asText()).isNotEqualTo(t.get("ticketCode").asText());
        assertThat(again.get("status").asText()).isEqualTo("VALID");
        verify(org, qrBeforeCancel, eventId).andExpect(status().isNotFound());
        verify(org, qrNow(again), eventId).andExpect(status().isOk());
        mvc.perform(auth(post("/api/events/" + eventId + "/book"), user)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode").value("ALREADY_REGISTERED"));
    }

    @Test
    void legacyTicketsKeepWorkingWithManualCodeUntilMigration() throws Exception {
        String admin = adminToken();
        String org = newOrganizerToken(admin);
        String user = newUserToken();
        long eventId = liveEvent(admin);
        JsonNode t = book(user, eventId);                         // issue-secrets=false: hành vi cũ
        assertThat(t.get("qrSecret").isNull()).isTrue();
        String code = t.get("ticketCode").asText();
        verify(org, code.toLowerCase(), eventId).andExpect(status().isOk());

        assertThat(cancelStatus(user, t.get("ticketId").asLong())).isEqualTo(204);
        verify(org, code, eventId).andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode").value("TICKET_CANCELLED"));
        checkIn(org, code, eventId).andExpect(status().isConflict());
    }

    @Test
    void migrationHardensOnlyUnusedLegacyTickets() throws Exception {
        String admin = adminToken();
        String org = newOrganizerToken(admin);
        long eventId = liveEvent(admin);
        long unusedId = book(newUserToken(), eventId).get("ticketId").asLong();
        JsonNode used = book(newUserToken(), eventId);
        // Giả lập mã kiểu cũ (5 ký tự hex, đoán được)
        String legacyUnused = "EVT-2026-" + UUID.randomUUID().toString().substring(0, 5).toUpperCase();
        String legacyUsed = "EVT-2026-" + UUID.randomUUID().toString().substring(0, 5).toUpperCase();
        tx.executeWithoutResult(s -> {
            ticketRepository.findById(unusedId).orElseThrow().setTicketCode(legacyUnused);
            ticketRepository.findById(used.get("ticketId").asLong()).orElseThrow().setTicketCode(legacyUsed);
        });
        checkIn(org, legacyUsed, eventId).andExpect(status().isOk());

        TicketHardeningMigration m = new TicketHardeningMigration(ticketRepository, codeGen, tx, true);
        m.run();
        m.run();                                                    // chạy lại vô hại

        tx.executeWithoutResult(s -> {
            Ticket u = ticketRepository.findById(unusedId).orElseThrow();
            assertThat(u.getQrSecret()).isNotNull();
            assertThat(u.getTicketCode()).isNotEqualTo(legacyUnused).doesNotMatch(TicketCodeGenerator.LEGACY_CODE_REGEX);
            Ticket c = ticketRepository.findById(used.get("ticketId").asLong()).orElseThrow();
            assertThat(c.getTicketCode()).isEqualTo(legacyUsed);   // vé đã check-in giữ mã (lịch sử)
            assertThat(c.getQrSecret()).isNotNull();
        });
        assertThatThrownBy(
                () -> new TicketHardeningMigration(ticketRepository, codeGen, tx, false).run())
                .isInstanceOf(IllegalStateException.class);
    }

    /** Hai máy quét cùng lúc một vé → đúng một máy thành công (kể cả bản có ảnh: ảnh của bên thua bị xóa). */
    @Test
    void concurrentCheckInsAdmitExactlyOnce() throws Exception {
        String admin = adminToken();
        String org = newOrganizerToken(admin);
        String user = newUserToken();
        ExecutorService pool = Executors.newFixedThreadPool(4);
        try {
            for (int i = 0; i < 8; i++) {
                long eventId = liveEvent(admin);
                String code = book(user, eventId).get("ticketCode").asText();
                boolean withPhoto = i % 2 == 0;
                long photosBefore = privatePhotoCount();
                CountDownLatch go = new CountDownLatch(1);
                List<Future<Integer>> results = new ArrayList<>();
                for (int k = 0; k < 4; k++) {
                    results.add(pool.submit(() -> {
                        go.await();
                        if (withPhoto) {
                            return mvc.perform(auth(multipart("/api/check-ins/with-photo")
                                            .file(new MockMultipartFile("photo", "p.png", "image/png", pngBytes()))
                                            .param("ticketCode", code).param("eventId", String.valueOf(eventId)), org))
                                    .andReturn().getResponse().getStatus();
                        }
                        return checkIn(org, code, eventId).andReturn().getResponse().getStatus();
                    }));
                }
                go.countDown();
                List<Integer> statuses = new ArrayList<>();
                for (Future<Integer> f : results) statuses.add(f.get(60, TimeUnit.SECONDS));
                assertThat(statuses).as("vòng %d: %s", i, statuses).containsOnlyOnce(200).containsOnly(200, 409);
                assertThat(checkInRepository.countByTicketBookingEventId(eventId)).isEqualTo(1);
                if (withPhoto) assertThat(privatePhotoCount()).as("ảnh mồ côi").isEqualTo(photosBefore + 1);
            }
        } finally {
            pool.shutdownNow();
        }
    }

    /**
     * Một luồng hủy, một luồng check-in cùng lúc (vé chưa có và đã có qr_secret): không bao giờ có vé vừa
     * CHECKED_IN vừa thuộc booking CANCELLED; đúng một thao tác thành công.
     */
    @Test
    void cancelVersusCheckInRaceNeverAdmitsCancelledTicket() throws Exception {
        String admin = adminToken();
        String org = newOrganizerToken(admin);
        String user = newUserToken();
        ExecutorService pool = Executors.newFixedThreadPool(2);
        int cancelWins = 0, checkInWins = 0;
        try {
            for (int i = 0; i < 50; i++) {
                issueSecrets(i % 2 == 1);
                long eventId = liveEvent(admin);
                JsonNode t = book(user, eventId);
                long ticketId = t.get("ticketId").asLong();
                String raw = t.get("qrSecret").isNull() ? t.get("ticketCode").asText() : qrNow(t);
                CountDownLatch go = new CountDownLatch(1);
                Future<Integer> cancel = pool.submit(() -> { go.await(); return cancelStatus(user, ticketId); });
                Future<Integer> scan = pool.submit(() -> {
                    go.await();
                    return checkIn(org, raw, eventId).andReturn().getResponse().getStatus();
                });
                go.countDown();
                int c = cancel.get(60, TimeUnit.SECONDS), s = scan.get(60, TimeUnit.SECONDS);
                assertThat((c == 204 ? 1 : 0) + (s == 200 ? 1 : 0)).as("vòng %d: cancel=%d checkin=%d", i, c, s)
                        .isEqualTo(1);
                if (c == 204) cancelWins++; else checkInWins++;
                tx.executeWithoutResult(st -> {
                    Ticket db = ticketRepository.findById(ticketId).orElseThrow();
                    assertThat(db.getStatus() == TicketStatus.CHECKED_IN
                            && db.getBooking().getStatus() == BookingStatus.CANCELLED).isFalse();
                });
            }
        } finally {
            pool.shutdownNow();
        }
        System.out.printf("cancel-vs-checkin: cancel thắng %d, check-in thắng %d%n", cancelWins, checkInWins);
    }

    private static long privatePhotoCount() throws IOException {
        Path dir = Paths.get("./target/test-private-uploads/checkins");
        if (!Files.isDirectory(dir)) return 0;
        try (Stream<Path> s = Files.list(dir)) {
            return s.count();
        }
    }
}
