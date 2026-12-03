package com.eventqr.backend;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;

import java.time.LocalDateTime;
import java.util.Map;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Bộ test hồi quy cho các luồng nghiệp vụ hiện có (R1–R13 trong KE_HOACH_BAO_MAT.md).
 * Mọi Phase bảo mật phải giữ bộ test này xanh.
 */
class FunctionalRegressionTest extends RegressionTestSupport {

    @Test
    void r1_r2_registerAndLoginAllRoles() throws Exception {
        String admin = adminToken();
        String user = newUserToken();
        String org = newOrganizerToken(admin);

        mvc.perform(auth(get("/api/users/me"), user)).andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("USER"));
        mvc.perform(auth(get("/api/users/me"), org)).andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("ORGANIZER"));
        mvc.perform(auth(get("/api/users/me"), admin)).andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("ADMIN"));
    }

    @Test
    void wrongPasswordIsRejected() throws Exception {
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("email", ADMIN_EMAIL, "password", "sai-mat-khau"))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.errorCode").value("INVALID_CREDENTIALS"));
    }

    @Test
    void r3_to_r6_eventListingBookingAndCancel() throws Exception {
        String admin = adminToken();
        String user = newUserToken();
        LocalDateTime start = LocalDateTime.now().plusDays(10);
        long eventId = createEvent(admin, start, start.plusHours(3), 50);

        mvc.perform(auth(get("/api/events"), user)).andExpect(status().isOk());
        mvc.perform(auth(get("/api/events/" + eventId), user)).andExpect(status().isOk())
                .andExpect(jsonPath("$.remainingSeats").value(50));

        JsonNode ticket = book(user, eventId);
        long ticketId = ticket.get("ticketId").asLong();

        // R5: đặt lại cùng sự kiện
        mvc.perform(auth(post("/api/events/" + eventId + "/book"), user))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode").value("ALREADY_REGISTERED"));

        mvc.perform(auth(get("/api/tickets/me"), user)).andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)));
        mvc.perform(auth(get("/api/tickets/" + ticketId), user)).andExpect(status().isOk());

        // R6: hủy vé trong hạn → vé biến mất, slot được trả lại
        mvc.perform(auth(put("/api/tickets/" + ticketId + "/cancel"), user)).andExpect(status().isNoContent());
        mvc.perform(auth(get("/api/tickets/me"), user)).andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));
        mvc.perform(auth(get("/api/events/" + eventId), user)).andExpect(status().isOk())
                .andExpect(jsonPath("$.remainingSeats").value(50));
    }

    @Test
    void r7_r8_r13_checkInFlow() throws Exception {
        String admin = adminToken();
        String user = newUserToken();
        String org = newOrganizerToken(admin);
        LocalDateTime start = LocalDateTime.now().plusHours(1);
        long eventId = createEvent(admin, start, start.plusHours(3), 10);
        String code = book(user, eventId).get("ticketCode").asText();

        mvc.perform(auth(get("/api/organizer/events"), org)).andExpect(status().isOk());
        mvc.perform(auth(get("/api/tickets/verify").param("code", code).param("eventId", String.valueOf(eventId)), org))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("VALID"));

        mvc.perform(auth(post("/api/check-ins"), org).contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("ticketCode", code, "eventId", eventId))))
                .andExpect(status().isOk());

        // R8: quét lại
        mvc.perform(auth(post("/api/check-ins"), org).contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("ticketCode", code, "eventId", eventId))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode").value("TICKET_ALREADY_CHECKED_IN"));

        mvc.perform(auth(get("/api/events/" + eventId + "/attendees"), org)).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].ticketStatus").value("CHECKED_IN"));
        mvc.perform(auth(get("/api/organizer/check-ins/recent"), org)).andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)));

        // R12: admin xem lịch sử check-in
        mvc.perform(auth(get("/api/admin/events/" + eventId + "/check-ins"), admin)).andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)));
    }

    /** R7/R12 đúng như Flutter: check-in multipart kèm ảnh, rồi admin xem lịch sử và tải được ảnh. */
    @Test
    void r7_r12_checkInWithPhotoAndPhotoIsRetrievable() throws Exception {
        String admin = adminToken();
        String user = newUserToken();
        String org = newOrganizerToken(admin);
        LocalDateTime start = LocalDateTime.now().plusHours(1);
        long eventId = createEvent(admin, start, start.plusHours(3), 10);
        String code = book(user, eventId).get("ticketCode").asText();

        MockMultipartFile photo = new MockMultipartFile("photo", "photo.jpg", "image/png", pngBytes());
        mvc.perform(auth(multipart("/api/check-ins/with-photo").file(photo)
                                .param("ticketCode", code).param("eventId", String.valueOf(eventId)), org))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ticketCode").value(code));

        JsonNode history = body(mvc.perform(auth(get("/api/admin/events/" + eventId + "/check-ins"), admin))
                .andExpect(status().isOk()).andReturn());
        String photoUrl = history.get("content").get(0).get("photoUrl").asText();
        mvc.perform(auth(get(photoUrl), admin))
                .andExpect(status().isOk())
                .andExpect(content().bytes(pngBytes()));
    }

    @Test
    void r10_r11_adminManagesEventsAndUsers() throws Exception {
        String admin = adminToken();
        LocalDateTime start = LocalDateTime.now().plusDays(5);
        long eventId = createEvent(admin, start, start.plusHours(2), 20);

        Map<String, Object> update = Map.of("title", "Doi ten", "location", "HCM",
                "startTime", start.withNano(0).toString(), "endTime", start.plusHours(4).withNano(0).toString(),
                "capacity", 30);
        mvc.perform(auth(put("/api/events/" + eventId), admin).contentType(MediaType.APPLICATION_JSON)
                .content(json(update))).andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Doi ten"));
        // DB có CHECK end_time > start_time: thời gian bằng nhau phải là 400, không phải 500
        Map<String, Object> equalTimes = Map.of("title", "Sai gio", "location", "HCM",
                "startTime", start.withNano(0).toString(), "endTime", start.withNano(0).toString(), "capacity", 30);
        mvc.perform(auth(put("/api/events/" + eventId), admin).contentType(MediaType.APPLICATION_JSON)
                .content(json(equalTimes))).andExpect(status().isBadRequest());
        // DATETIME(6) lưu đến micro giây: lệch dưới 1µs vẫn là "bằng nhau" khi lưu → phải 400 (cả tạo lẫn sửa)
        LocalDateTime whole = start.withNano(0);
        Map<String, Object> subMicro = Map.of("title", "Le micro", "location", "HCM",
                "startTime", whole.toString(), "endTime", whole.withNano(400).toString(), "capacity", 30);
        mvc.perform(auth(put("/api/events/" + eventId), admin).contentType(MediaType.APPLICATION_JSON)
                .content(json(subMicro))).andExpect(status().isBadRequest());
        mvc.perform(auth(post("/api/events"), admin).contentType(MediaType.APPLICATION_JSON)
                .content(json(subMicro))).andExpect(status().isBadRequest());
        // Làm tròn như MySQL (nửa lên): .001234400 → .001234 và .001234600 → .001235 là hai giá trị khác nhau → hợp lệ
        Map<String, Object> straddle = Map.of("title", "Bien micro", "location", "HCM",
                "startTime", whole.withNano(1_234_400).toString(), "endTime", whole.withNano(1_234_600).toString(),
                "capacity", 30);
        mvc.perform(auth(put("/api/events/" + eventId), admin).contentType(MediaType.APPLICATION_JSON)
                .content(json(straddle))).andExpect(status().isOk());
        // Giá trị LƯU (đọc lại) chính là giá trị đã làm tròn – độc lập với chế độ làm tròn/cắt của phiên MySQL
        mvc.perform(auth(get("/api/events/" + eventId), admin)).andExpect(status().isOk())
                .andExpect(jsonPath("$.startTime").value(org.hamcrest.Matchers.endsWith(".001234")))
                .andExpect(jsonPath("$.endTime").value(org.hamcrest.Matchers.endsWith(".001235")));
        // .001234400 và .001234499 cùng làm tròn về .001234 → bằng nhau khi lưu → 400
        Map<String, Object> sameMicro = Map.of("title", "Cung micro", "location", "HCM",
                "startTime", whole.withNano(1_234_400).toString(), "endTime", whole.withNano(1_234_499).toString(),
                "capacity", 30);
        mvc.perform(auth(put("/api/events/" + eventId), admin).contentType(MediaType.APPLICATION_JSON)
                .content(json(sameMicro))).andExpect(status().isBadRequest());
        // Lệch phần lẻ giây (≥ 1µs) là khoảng hợp lệ, giữ nguyên độ chính xác như trước
        Map<String, Object> subSecond = Map.of("title", "Le giay", "location", "HCM",
                "startTime", whole.toString(), "endTime", whole.withNano(400_000_000).toString(), "capacity", 30);
        mvc.perform(auth(put("/api/events/" + eventId), admin).contentType(MediaType.APPLICATION_JSON)
                .content(json(subSecond))).andExpect(status().isOk());

        mvc.perform(auth(delete("/api/events/" + eventId), admin)).andExpect(status().isNoContent());

        mvc.perform(auth(get("/api/admin/users"), admin)).andExpect(status().isOk());
        mvc.perform(auth(get("/api/admin/events-checkin-summary"), admin)).andExpect(status().isOk());
        mvc.perform(auth(get("/api/admin/check-ins"), admin)).andExpect(status().isOk());
    }

    @Test
    void basicAccessControl() throws Exception {
        mvc.perform(get("/api/events")).andExpect(status().isUnauthorized());
        String user = newUserToken();
        mvc.perform(auth(get("/api/admin/users"), user)).andExpect(status().isForbidden());
        mvc.perform(auth(post("/api/check-ins"), user).contentType(MediaType.APPLICATION_JSON)
                .content(json(Map.of("ticketCode", "X", "eventId", 1)))).andExpect(status().isForbidden());
    }
}
