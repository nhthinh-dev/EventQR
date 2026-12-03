package com.eventqr.backend;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Tiện ích dùng chung cho các test hồi quy: đăng ký / đăng nhập / tạo sự kiện / đặt vé
 * thông qua API thật (để controller nhận được CustomUserDetails như khi chạy thật).
 *
 * <p>Test luôn chạy trên H2 in-memory: DataSource do {@link TestDataSourceConfig} tạo trực tiếp
 * (không bind bất kỳ thuộc tính spring.datasource.* nào), còn cấu hình test được nạp qua
 * {@link TestPropertySource} – ưu tiên cao hơn biến môi trường. Vì vậy {@code create-drop}
 * không bao giờ chạm vào CSDL thật.</p>
 */
@SpringBootTest
@Import(TestDataSourceConfig.class)
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestPropertySource(locations = "classpath:application-test.properties")
public abstract class RegressionTestSupport {

    public static final String ADMIN_EMAIL = "admin@gmail.com";
    public static final String ADMIN_PASSWORD = "admin123";
    public static final String STRONG_PASSWORD = "Passw0rd123";

    @Autowired protected MockMvc mvc;
    @Autowired protected ObjectMapper om;

    protected String json(Object o) throws Exception {
        return om.writeValueAsString(o);
    }

    protected JsonNode body(MvcResult r) throws Exception {
        return om.readTree(r.getResponse().getContentAsString());
    }

    protected MockHttpServletRequestBuilder auth(MockHttpServletRequestBuilder b, String token) {
        return b.header("Authorization", "Bearer " + token);
    }

    protected String uniqueEmail(String prefix) {
        return prefix + "-" + UUID.randomUUID().toString().substring(0, 8) + "@test.vn";
    }

    protected String login(String email, String password) throws Exception {
        MvcResult r = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("email", email, "password", password))))
                .andExpect(status().isOk()).andReturn();
        return body(r).get("token").asText();
    }

    protected String adminToken() throws Exception {
        return login(ADMIN_EMAIL, ADMIN_PASSWORD);
    }

    /** Đăng ký USER mới và trả về token. */
    protected String newUserToken() throws Exception {
        String email = uniqueEmail("user");
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("name", "Khach Test", "email", email, "password", STRONG_PASSWORD))))
                .andExpect(status().isCreated());
        return login(email, STRONG_PASSWORD);
    }

    /** Admin tạo ORGANIZER mới và trả về token. */
    protected String newOrganizerToken(String adminToken) throws Exception {
        String email = uniqueEmail("org");
        mvc.perform(auth(post("/api/admin/users"), adminToken).contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("name", "BTC Test", "email", email,
                                "password", STRONG_PASSWORD, "role", "ORGANIZER"))))
                .andExpect(status().isCreated());
        return login(email, STRONG_PASSWORD);
    }

    /** Admin tạo sự kiện; trả về id. */
    protected long createEvent(String adminToken, LocalDateTime start, LocalDateTime end, int capacity) throws Exception {
        Map<String, Object> req = new HashMap<>();
        req.put("title", "Su kien " + UUID.randomUUID().toString().substring(0, 6));
        req.put("location", "Ha Noi");
        req.put("startTime", start.withNano(0).toString());
        req.put("endTime", end.withNano(0).toString());
        req.put("capacity", capacity);
        MvcResult r = mvc.perform(auth(post("/api/events"), adminToken).contentType(MediaType.APPLICATION_JSON)
                        .content(json(req)))
                .andExpect(status().isCreated()).andReturn();
        return body(r).get("id").asLong();
    }

    /** Ảnh PNG hợp lệ (giải mã được) dùng cho các test upload. */
    protected static byte[] pngBytes() throws Exception {
        BufferedImage img = new BufferedImage(4, 4, BufferedImage.TYPE_INT_RGB);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(img, "png", out);
        return out.toByteArray();
    }

    /** USER đặt vé; trả về JSON TicketResponse. */
    protected JsonNode book(String userToken, long eventId) throws Exception {
        MvcResult r = mvc.perform(auth(post("/api/events/" + eventId + "/book"), userToken))
                .andExpect(status().isCreated()).andReturn();
        return body(r);
    }
}
