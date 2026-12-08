package com.eventqr.backend;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MvcResult;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Phase 4: phân công organizer theo sự kiện (chống IDOR), ảnh check-in riêng tư, từ chối mặc định, CORS. */
class EventAccessControlTest extends RegressionTestSupport {

    private record Account(long id, String email, String token) {}

    private Account newOrganizer(String admin) throws Exception {
        String email = uniqueEmail("org");
        MvcResult r = mvc.perform(auth(post("/api/admin/users"), admin).contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("name", "BTC", "email", email, "password", STRONG_PASSWORD,
                                "role", "ORGANIZER"))))
                .andExpect(status().isCreated()).andReturn();
        return new Account(body(r).get("id").asLong(), email, login(email, STRONG_PASSWORD));
    }

    private Map<String, Object> eventBody(List<Long> staffIds) {
        LocalDateTime start = LocalDateTime.now().plusHours(1).withNano(0);
        Map<String, Object> req = new HashMap<>();
        req.put("title", "Su kien " + UUID.randomUUID().toString().substring(0, 6));
        req.put("location", "Ha Noi");
        req.put("startTime", start.toString());
        req.put("endTime", start.plusHours(3).toString());
        req.put("capacity", 10);
        if (staffIds != null) req.put("staffIds", staffIds);
        return req;
    }

    private long createEventWithStaff(String admin, List<Long> staffIds) throws Exception {
        MvcResult r = mvc.perform(auth(post("/api/events"), admin).contentType(MediaType.APPLICATION_JSON)
                        .content(json(eventBody(staffIds))))
                .andExpect(status().isCreated()).andReturn();
        return body(r).get("id").asLong();
    }

    private void verifyStatus(String token, String code, long eventId, int expected) throws Exception {
        mvc.perform(auth(get("/api/tickets/verify").param("code", code).param("eventId", String.valueOf(eventId)), token))
                .andExpect(status().is(expected));
    }

    @Test
    void organizerOnlyOperatesAssignedEvents() throws Exception {
        String admin = adminToken();
        Account assigned = newOrganizer(admin);
        Account other = newOrganizer(admin);
        long eventId = createEventWithStaff(admin, List.of(assigned.id()));
        String code = book(newUserToken(), eventId).get("ticketCode").asText();

        mvc.perform(auth(get("/api/admin/events/" + eventId + "/staff"), admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$", contains((int) assigned.id())));

        // Organizer không được giao: danh sách khách, soát vé, check-in đều 403 NOT_EVENT_STAFF
        mvc.perform(auth(get("/api/events/" + eventId + "/attendees"), other.token()))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.errorCode").value("NOT_EVENT_STAFF"));
        mvc.perform(auth(get("/api/tickets/verify").param("code", code).param("eventId", String.valueOf(eventId)),
                        other.token()))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.errorCode").value("NOT_EVENT_STAFF"));
        mvc.perform(auth(post("/api/check-ins"), other.token()).contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("ticketCode", code, "eventId", eventId))))
                .andExpect(status().isForbidden());
        // Không thấy sự kiện đó trong "sự kiện của tôi"
        mvc.perform(auth(get("/api/organizer/events"), other.token())).andExpect(status().isOk())
                .andExpect(jsonPath("$[*].id", not(hasItem((int) eventId))));
        // Id không tồn tại cũng 403 với organizer (không lộ id nào hợp lệ); admin mới thấy 404
        mvc.perform(auth(get("/api/events/99999999/attendees"), other.token())).andExpect(status().isForbidden());
        mvc.perform(auth(get("/api/events/99999999/attendees"), admin)).andExpect(status().isNotFound());

        // Organizer được giao vẫn làm được như cũ
        mvc.perform(auth(get("/api/organizer/events"), assigned.token())).andExpect(status().isOk())
                .andExpect(jsonPath("$[*].id", hasItem((int) eventId)));
        verifyStatus(assigned.token(), code, eventId, 200);
        mvc.perform(auth(post("/api/check-ins"), assigned.token()).contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("ticketCode", code, "eventId", eventId))))
                .andExpect(status().isOk());
        mvc.perform(auth(get("/api/events/" + eventId + "/attendees"), assigned.token())).andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].ticketStatus").value("CHECKED_IN"))
                .andExpect(jsonPath("$[0].checkedInAt").isNotEmpty());
        mvc.perform(auth(get("/api/organizer/events"), assigned.token()))
                .andExpect(jsonPath("$[?(@.id == " + eventId + ")].checkedInCount", contains(1)))
                .andExpect(jsonPath("$[?(@.id == " + eventId + ")].registeredCount", contains(1)));
    }

    @Test
    void ticketOfAnotherEventLooksLikeNonexistentTicket() throws Exception {
        String admin = adminToken();
        Account org = newOrganizer(admin);
        long eventA = createEventWithStaff(admin, List.of(org.id()));
        long eventB = createEventWithStaff(admin, List.of(org.id()));
        String codeB = book(newUserToken(), eventB).get("ticketCode").asText();

        mvc.perform(auth(get("/api/tickets/verify").param("code", codeB).param("eventId", String.valueOf(eventA)),
                        org.token()))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.errorCode").value("TICKET_NOT_FOUND"));
        mvc.perform(auth(get("/api/tickets/verify").param("code", "KHONG-CO").param("eventId", String.valueOf(eventA)),
                        org.token()))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.errorCode").value("TICKET_NOT_FOUND"));
        mvc.perform(auth(post("/api/check-ins"), org.token()).contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("ticketCode", codeB, "eventId", eventA))))
                .andExpect(status().isNotFound());
    }

    @Test
    void createWithoutStaffIdsAssignsAllActiveOrganizersAndUpdateReplacesOrRevokes() throws Exception {
        String admin = adminToken();
        Account a = newOrganizer(admin);
        Account b = newOrganizer(admin);
        long eventId = createEventWithStaff(admin, null);           // hành vi cũ: mọi organizer
        String code = book(newUserToken(), eventId).get("ticketCode").asText();
        mvc.perform(auth(get("/api/admin/events/" + eventId + "/staff"), admin))
                .andExpect(jsonPath("$", hasItems((int) a.id(), (int) b.id())));

        // Sửa KHÔNG gửi staffIds → giữ nguyên
        mvc.perform(auth(put("/api/events/" + eventId), admin).contentType(MediaType.APPLICATION_JSON)
                .content(json(eventBody(null)))).andExpect(status().isOk());
        mvc.perform(auth(get("/api/admin/events/" + eventId + "/staff"), admin))
                .andExpect(jsonPath("$", hasItems((int) a.id(), (int) b.id())));

        // Thay bằng [a] (gửi trùng lặp cũng được) → b mất quyền
        mvc.perform(auth(put("/api/events/" + eventId), admin).contentType(MediaType.APPLICATION_JSON)
                .content(json(eventBody(List.of(a.id(), a.id()))))).andExpect(status().isOk());
        mvc.perform(auth(get("/api/admin/events/" + eventId + "/staff"), admin))
                .andExpect(jsonPath("$", contains((int) a.id())));
        verifyStatus(b.token(), code, eventId, 403);
        verifyStatus(a.token(), code, eventId, 200);

        // [] → thu hồi toàn bộ
        mvc.perform(auth(put("/api/events/" + eventId), admin).contentType(MediaType.APPLICATION_JSON)
                .content(json(eventBody(List.of())))).andExpect(status().isOk());
        mvc.perform(auth(get("/api/admin/events/" + eventId + "/staff"), admin)).andExpect(jsonPath("$", hasSize(0)));
        verifyStatus(a.token(), code, eventId, 403);
    }

    @Test
    void staffIdsMustBeExistingOrganizers() throws Exception {
        String admin = adminToken();
        MvcResult users = mvc.perform(auth(get("/api/admin/users"), admin)).andReturn();
        long userId = -1;
        for (JsonNode u : body(users)) if ("ADMIN".equals(u.get("role").asText())) userId = u.get("id").asLong();

        for (List<Long> bad : List.of(List.of(userId), List.of(987654321L))) {
            mvc.perform(auth(post("/api/events"), admin).contentType(MediaType.APPLICATION_JSON)
                            .content(json(eventBody(bad))))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errorCode").value("VALIDATION_ERROR"));
        }
        Map<String, Object> withNull = eventBody(null);
        withNull.put("staffIds", java.util.Arrays.asList(1L, null));
        mvc.perform(auth(post("/api/events"), admin).contentType(MediaType.APPLICATION_JSON).content(json(withNull)))
                .andExpect(status().isBadRequest());
        mvc.perform(auth(get("/api/admin/events/99999999/staff"), admin)).andExpect(status().isNotFound());
    }

    @Test
    void deleteEventRemovesStaffAssignments() throws Exception {
        String admin = adminToken();
        Account org = newOrganizer(admin);
        long eventId = createEventWithStaff(admin, List.of(org.id()));
        mvc.perform(auth(delete("/api/events/" + eventId), admin)).andExpect(status().isNoContent());
        mvc.perform(auth(get("/api/organizer/events"), org.token()))
                .andExpect(jsonPath("$[*].id", not(hasItem((int) eventId))));
    }

    @Test
    void checkInPhotosArePrivate() throws Exception {
        String admin = adminToken();
        Account org = newOrganizer(admin);
        Account other = newOrganizer(admin);
        String user = newUserToken();
        long eventId = createEventWithStaff(admin, List.of(org.id()));
        String code = book(user, eventId).get("ticketCode").asText();

        mvc.perform(auth(multipart("/api/check-ins/with-photo")
                        .file(new MockMultipartFile("photo", "a.png", "image/png", pngBytes()))
                        .param("ticketCode", code).param("eventId", String.valueOf(eventId)), org.token()))
                .andExpect(status().isOk());
        String url = body(mvc.perform(auth(get("/api/events/" + eventId + "/attendees"), org.token())).andReturn())
                .get(0).get("photoUrl").asText();
        assertThat(url).matches("^/api/files/checkins/[0-9a-f-]{36}\\.png$");
        String name = url.substring(url.lastIndexOf('/') + 1);

        mvc.perform(get(url)).andExpect(status().isUnauthorized());
        mvc.perform(auth(get(url), user)).andExpect(status().isForbidden());
        mvc.perform(auth(get(url), other.token())).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value("NOT_EVENT_STAFF"));
        for (String token : List.of(org.token(), admin)) {
            mvc.perform(auth(get(url), token)).andExpect(status().isOk())
                    .andExpect(header().string(HttpHeaders.CACHE_CONTROL, containsString("no-store")))
                    .andExpect(content().contentType(MediaType.IMAGE_PNG))
                    .andExpect(content().bytes(pngBytes()));
        }
        // Không có đường tĩnh nào tới ảnh check-in
        mvc.perform(get("/uploads/" + name)).andExpect(status().is(not(200)));
        mvc.perform(get("/uploads/events/" + name)).andExpect(status().is(not(200)));
        mvc.perform(auth(get("/uploads/" + name), admin)).andExpect(status().is(not(200)));
        // Tên file lạ / không có check-in tương ứng → 404, không đọc gì từ đĩa
        mvc.perform(auth(get("/api/files/checkins/..%2F..%2Fsecrets.properties"), admin)).andExpect(status().is(not(200)));
        mvc.perform(auth(get("/api/files/checkins/abc.png"), admin)).andExpect(status().isNotFound());
        mvc.perform(auth(get("/api/files/checkins/" + UUID.randomUUID() + ".png"), admin))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.errorCode").value("FILE_NOT_FOUND"));
    }

    @Test
    void eventImagesStayPublic() throws Exception {
        String admin = adminToken();
        MvcResult r = mvc.perform(auth(multipart("/api/admin/upload-image")
                        .file(new MockMultipartFile("file", "x.png", "image/png", pngBytes())), admin))
                .andExpect(status().isOk()).andReturn();
        String url = body(r).get("imageUrl").asText();
        assertThat(url).startsWith("/uploads/events/");
        mvc.perform(get(url)).andExpect(status().isOk()).andExpect(content().bytes(pngBytes()));
    }

    @Test
    void verifyMasksPhone() throws Exception {
        String admin = adminToken();
        Account org = newOrganizer(admin);
        String email = uniqueEmail("phone");
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("name", "Co SDT", "email", email, "password", STRONG_PASSWORD,
                                "phone", "0912345678"))))
                .andExpect(status().isCreated());
        long eventId = createEventWithStaff(admin, List.of(org.id()));
        String code = book(login(email, STRONG_PASSWORD), eventId).get("ticketCode").asText();
        mvc.perform(auth(get("/api/tickets/verify").param("code", code).param("eventId", String.valueOf(eventId)),
                        org.token()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.attendeePhone").value("09****5678"));
    }

    @Test
    void undeclaredEndpointsAreDeniedAndRolesAreEnforced() throws Exception {
        String admin = adminToken();
        String user = newUserToken();
        mvc.perform(auth(get("/api/khong-ton-tai"), user)).andExpect(status().isForbidden());
        mvc.perform(auth(get("/api/users"), admin)).andExpect(status().isForbidden());
        mvc.perform(auth(get("/actuator/health"), admin)).andExpect(status().isForbidden());
        mvc.perform(get("/api/khong-ton-tai")).andExpect(status().isUnauthorized());
        mvc.perform(auth(get("/api/admin/events/1/staff"), user)).andExpect(status().isForbidden());
        mvc.perform(auth(get("/api/organizer/events"), user)).andExpect(status().isForbidden());
        mvc.perform(auth(get("/api/tickets/verify").param("code", "X").param("eventId", "1"), admin))
                .andExpect(status().isForbidden());
        mvc.perform(auth(get("/api/tickets/me"), admin)).andExpect(status().isForbidden());
        mvc.perform(auth(get("/api/users/me"), user)).andExpect(status().isOk());
    }

    @Test
    void corsAllowsConfiguredOriginsOnly() throws Exception {
        mvc.perform(options("/api/auth/login").header(HttpHeaders.ORIGIN, "http://localhost:5555")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS, "content-type"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, "http://localhost:5555"))
                .andExpect(header().doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_CREDENTIALS));
        mvc.perform(options("/api/auth/login").header(HttpHeaders.ORIGIN, "https://evil.example")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST"))
                .andExpect(status().isForbidden())
                .andExpect(header().doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN));
    }
}
