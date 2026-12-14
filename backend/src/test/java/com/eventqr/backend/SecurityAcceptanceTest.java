package com.eventqr.backend;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.servlet.mvc.method.RequestMappingInfo;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Phase 8: nghiệm thu – ma trận phân quyền (mục 8.2) và các tiêu chí chưa có test riêng (xem NGHIEM_THU_BAO_MAT.md). */
class SecurityAcceptanceTest extends RegressionTestSupport {

    @Autowired @Qualifier("requestMappingHandlerMapping") RequestMappingHandlerMapping mappings;

    private record Organizer(long id, String token) {}

    private Organizer organizer(String admin) throws Exception {
        String email = uniqueEmail("org");
        long id = body(mvc.perform(auth(post("/api/admin/users"), admin).contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("name", "BTC", "email", email, "password", STRONG_PASSWORD,
                                "role", "ORGANIZER"))))
                .andExpect(status().isCreated()).andReturn()).get("id").asLong();
        return new Organizer(id, login(email, STRONG_PASSWORD));
    }

    private String eventJson(List<Long> staffIds) throws Exception {
        LocalDateTime start = LocalDateTime.now().plusHours(1).withNano(0);
        return json(Map.of("title", "Ma tran", "location", "Ha Noi", "startTime", start.toString(),
                "endTime", start.plusHours(3).toString(), "capacity", 10, "staffIds", staffIds));
    }

    @Test
    void authorizationMatrix() throws Exception {
        String admin = adminToken();
        Organizer assigned = organizer(admin);
        Organizer outsider = organizer(admin);
        String owner = newUserToken();
        String event = eventJson(List.of(assigned.id()));
        long eventId = body(mvc.perform(auth(post("/api/events"), admin).contentType(MediaType.APPLICATION_JSON)
                .content(event)).andExpect(status().isCreated()).andReturn()).get("id").asLong();
        JsonNode ticket = book(owner, eventId);
        String code = ticket.get("ticketCode").asText();

        // Một check-in có ảnh để thử quyền xem ảnh
        String scanned = book(newUserToken(), eventId).get("ticketCode").asText();
        mvc.perform(auth(checkIn(scanned, eventId), assigned.token())).andExpect(status().isOk());
        String photo = null;
        for (JsonNode a : body(mvc.perform(auth(get("/api/events/" + eventId + "/attendees"), admin)).andReturn())) {
            if (a.hasNonNull("photoUrl")) photo = a.get("photoUrl").asText();
        }
        String photoUrl = photo;
        assertThat(photoUrl).startsWith("/api/files/checkins/");

        // Cột: ẩn danh, USER (không phải chủ vé), ORGANIZER được gán, ORGANIZER không gán, ADMIN
        String[] tokens = {null, newUserToken(), assigned.token(), outsider.token(), admin};
        List<String> wrong = new ArrayList<>();
        row(wrong, tokens, "GET events", () -> get("/api/events"), 401, 200, 200, 200, 200);
        row(wrong, tokens, "POST events", () -> post("/api/events").contentType(MediaType.APPLICATION_JSON)
                .content(event), 401, 403, 403, 403, 201);
        row(wrong, tokens, "POST book", () -> post("/api/events/" + eventId + "/book"), 401, 201, 403, 403, 403);
        row(wrong, tokens, "GET ticket của người khác", () -> get("/api/tickets/" + ticket.get("ticketId").asLong()),
                401, 403, 403, 403, 403);
        row(wrong, tokens, "GET verify", () -> get("/api/tickets/verify").param("code", code)
                .param("eventId", String.valueOf(eventId)), 401, 403, 200, 403, 403);
        row(wrong, tokens, "POST with-photo", () -> checkIn(code, eventId), 401, 403, 200, 403, 403);
        row(wrong, tokens, "GET attendees", () -> get("/api/events/" + eventId + "/attendees"), 401, 403, 200, 403, 200);
        row(wrong, tokens, "GET ảnh check-in", () -> get(photoUrl), 401, 403, 200, 403, 200);
        row(wrong, tokens, "GET admin/users", () -> get("/api/admin/users"), 401, 403, 403, 403, 200);
        row(wrong, tokens, "GET admin/audit-logs", () -> get("/api/admin/audit-logs"), 401, 403, 403, 403, 200);
        assertThat(wrong).isEmpty();
    }

    private MockHttpServletRequestBuilder checkIn(String code, long eventId) {
        try {
            return multipart("/api/check-ins/with-photo")
                    .file(new MockMultipartFile("photo", "a.png", "image/png", pngBytes()))
                    .param("ticketCode", code).param("eventId", String.valueOf(eventId));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private void row(List<String> wrong, String[] tokens, String name, Supplier<MockHttpServletRequestBuilder> req,
                     int... expected) throws Exception {
        String[] roles = {"ẩn danh", "USER", "ORG được gán", "ORG không gán", "ADMIN"};
        for (int i = 0; i < tokens.length; i++) {
            MockHttpServletRequestBuilder r = req.get();
            int actual = mvc.perform(tokens[i] == null ? r : auth(r, tokens[i])).andReturn().getResponse().getStatus();
            if (actual != expected[i]) wrong.add(name + " / " + roles[i] + ": " + actual + ", cần " + expected[i]);
        }
    }

    /** Quét MỌI endpoint đang có: thêm endpoint mới mà quên khai báo quyền thì test này báo ngay. */
    @Test
    void everyApiEndpointRejectsAnonymousExceptLoginAndRegister() throws Exception {
        Set<String> open = new HashSet<>();
        int checked = 0;
        for (RequestMappingInfo info : mappings.getHandlerMethods().keySet()) {
            for (String pattern : info.getPatternValues()) {
                if (!pattern.startsWith("/api/")) continue;
                for (RequestMethod m : info.getMethodsCondition().getMethods()) {
                    checked++;
                    String url = pattern.replaceAll("\\{[^/]+}", "1");
                    int status = mvc.perform(request(HttpMethod.valueOf(m.name()), url))
                            .andReturn().getResponse().getStatus();
                    if (status != 401) open.add(m + " " + pattern);
                }
            }
        }
        assertThat(checked).isGreaterThan(20);
        assertThat(open).containsExactlyInAnyOrder("POST /api/auth/login", "POST /api/auth/register");
    }

    @Test
    void sqlInjectionInLoginIsJustAWrongCredential() throws Exception {
        for (String payload : List.of("' OR 1=1 --", "admin@gmail.com' --", "' UNION SELECT * FROM users --")) {
            mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                            .content(json(Map.of("email", payload, "password", payload))))
                    .andExpect(status().is4xxClientError())
                    .andExpect(jsonPath("$.token").doesNotExist());
            mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                            .content(json(Map.of("email", uniqueEmail("sqli"), "password", payload))))
                    .andExpect(status().isUnauthorized());
        }
    }

    @Test
    void sourceHasNoNativeOrJdbcQueries() throws Exception {
        Pattern raw = Pattern.compile("createNativeQuery|nativeQuery\\s*=\\s*true|JdbcTemplate|createStatement\\(");
        try (Stream<Path> files = Files.walk(Path.of("src/main/java"))) {
            List<Path> sources = files.filter(p -> p.toString().endsWith(".java")).toList();
            assertThat(sources).hasSizeGreaterThan(50);
            for (Path p : sources) assertThat(Files.readString(p)).as(p.toString()).doesNotContainPattern(raw);
        }
    }

    @Test
    void hstsIsSentOnlyOverHttps() throws Exception {
        mvc.perform(get("/api/events").secure(true)).andExpect(header().exists("Strict-Transport-Security"));
        mvc.perform(get("/api/events")).andExpect(header().doesNotExist("Strict-Transport-Security"));
    }
}
