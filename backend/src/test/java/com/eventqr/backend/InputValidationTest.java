package com.eventqr.backend;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.zip.CRC32;

import static org.hamcrest.Matchers.lessThanOrEqualTo;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Phase 1 – mọi đầu vào sai trả 400 (không còn 500), upload chỉ nhận ảnh JPEG/PNG thật. */
class InputValidationTest extends RegressionTestSupport {

    private Map<String, Object> register(String password) {
        Map<String, Object> m = new HashMap<>();
        m.put("name", "Kiem tra");
        m.put("email", uniqueEmail("val"));
        m.put("password", password);
        return m;
    }

    @Test
    void registerRejectsWeakLongPhoneAndFutureDob() throws Exception {
        Map<String, Object> phone = register(STRONG_PASSWORD);
        phone.put("phone", "0".repeat(50));
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content(json(phone)))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errorCode").value("VALIDATION_ERROR"));

        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content(json(register("abcdefgh"))))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content(json(register("abc123"))))
                .andExpect(status().isBadRequest());

        Map<String, Object> dob = register(STRONG_PASSWORD);
        dob.put("dob", LocalDateTime.now().plusDays(3).toLocalDate().toString());
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content(json(dob)))
                .andExpect(status().isBadRequest());

        // Số hợp lệ và trường rỗng (app gửi "" khi bỏ trống) vẫn được nhận
        Map<String, Object> ok = register(STRONG_PASSWORD);
        ok.put("phone", "0912345678");
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content(json(ok)))
                .andExpect(status().isCreated());
        Map<String, Object> empty = register(STRONG_PASSWORD);
        empty.put("phone", "");
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content(json(empty)))
                .andExpect(status().isCreated());
    }

    /** ≤ 72 ký tự nhưng > 72 byte UTF-8 → BCrypt sẽ cắt âm thầm → phải từ chối WEAK_PASSWORD. */
    @Test
    void passwordOverBcryptByteLimitIsRejected() throws Exception {
        String pwd = "ắ".repeat(30) + "a1";
        org.assertj.core.api.Assertions.assertThat(pwd.length()).isLessThanOrEqualTo(72);
        org.assertj.core.api.Assertions.assertThat(pwd.getBytes(StandardCharsets.UTF_8).length).isGreaterThan(72);
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content(json(register(pwd))))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errorCode").value("WEAK_PASSWORD"));
    }

    @Test
    void malformedRequestsAreBadRequestNotServerError() throws Exception {
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content("{khong-phai-json"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errorCode").value("VALIDATION_ERROR"));
        String user = newUserToken();
        mvc.perform(auth(get("/api/events/abc"), user)).andExpect(status().isBadRequest());
        mvc.perform(auth(get("/api/events").param("page", "x"), user)).andExpect(status().isBadRequest());
        mvc.perform(auth(put("/api/users/me"), user).contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("phone", "abc"))))
                .andExpect(status().isBadRequest());
        mvc.perform(auth(put("/api/users/me"), user).contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("name", "x".repeat(101)))))
                .andExpect(status().isBadRequest());
    }

    @Test
    void pageSizeIsClamped() throws Exception {
        String user = newUserToken();
        mvc.perform(auth(get("/api/events").param("size", "100000").param("page", "-5"), user))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.size").value(lessThanOrEqualTo(100)))
                .andExpect(jsonPath("$.page").value(0));
        mvc.perform(auth(get("/api/admin/check-ins").param("size", "0"), adminToken()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.size").value(1));
    }

    @Test
    void adminInputsAreValidated() throws Exception {
        String admin = adminToken();
        mvc.perform(auth(post("/api/admin/users"), admin).contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("name", "X", "email", uniqueEmail("a"), "password", STRONG_PASSWORD, "role", "ADMIN"))))
                .andExpect(status().isBadRequest());

        LocalDateTime start = LocalDateTime.now().plusDays(3).withNano(0);
        Map<String, Object> ev = new HashMap<>(Map.of("title", "T", "location", "L",
                "startTime", start.toString(), "endTime", start.plusHours(1).toString(), "capacity", 10));
        ev.put("imageUrl", "javascript:alert(1)");
        mvc.perform(auth(post("/api/events"), admin).contentType(MediaType.APPLICATION_JSON).content(json(ev)))
                .andExpect(status().isBadRequest());
        ev.put("imageUrl", "/uploads/../secrets.properties");
        mvc.perform(auth(post("/api/events"), admin).contentType(MediaType.APPLICATION_JSON).content(json(ev)))
                .andExpect(status().isBadRequest());
        ev.put("imageUrl", "");
        ev.put("status", "DELETED");
        mvc.perform(auth(post("/api/events"), admin).contentType(MediaType.APPLICATION_JSON).content(json(ev)))
                .andExpect(status().isBadRequest());
        ev.put("status", "closed");
        ev.put("capacity", 1_000_000);
        mvc.perform(auth(post("/api/events"), admin).contentType(MediaType.APPLICATION_JSON).content(json(ev)))
                .andExpect(status().isBadRequest());
        ev.put("capacity", 10);
        mvc.perform(auth(post("/api/events"), admin).contentType(MediaType.APPLICATION_JSON).content(json(ev)))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.status").value("CLOSED"));
    }

    @Test
    void uploadAcceptsOnlyRealImages() throws Exception {
        String admin = adminToken();
        // Ảnh thật: nhận, kể cả khi client gửi Content-Type chung chung (Flutter gửi application/octet-stream)
        mvc.perform(auth(multipart("/api/admin/upload-image")
                        .file(new MockMultipartFile("file", "a.bin", "application/octet-stream", pngBytes())), admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.imageUrl").value(startsWith("/uploads/")))
                .andExpect(jsonPath("$.imageUrl").value(org.hamcrest.Matchers.endsWith(".png")));
        mvc.perform(auth(multipart("/api/admin/upload-image")
                        .file(new MockMultipartFile("file", "a.jpg", "image/jpeg", jpegBytes())), admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.imageUrl").value(org.hamcrest.Matchers.endsWith(".jpg")));

        byte[] html = "<html><script>alert(1)</script></html>".getBytes(StandardCharsets.UTF_8);
        byte[] png = pngBytes();
        byte[] jpg = jpegBytes();
        byte[][] rejected = {
                html,                                              // .html đổi tên thành .png
                Arrays.copyOf(png, png.length / 2),                 // PNG cụt (header đúng)
                Arrays.copyOf(jpg, jpg.length / 2),                 // JPEG cụt
                corruptMiddle(png),                                 // PNG hỏng ở giữa
                hugeDeclaredPng(),                                  // khai báo 100000×100000
                new byte[0]};
        for (byte[] bad : rejected) {
            mvc.perform(auth(multipart("/api/admin/upload-image")
                            .file(new MockMultipartFile("file", "x.png", "image/png", bad)), admin))
                    .andExpect(status().isBadRequest());
        }
        mvc.perform(auth(multipart("/api/admin/upload-image")
                        .file(new MockMultipartFile("file", "x.png", "image/png", html)), admin))
                .andExpect(jsonPath("$.errorCode").value("INVALID_FILE_TYPE"));
    }

    static byte[] jpegBytes() throws Exception {
        BufferedImage img = new BufferedImage(32, 32, BufferedImage.TYPE_INT_RGB);
        for (int i = 0; i < 32; i++) img.setRGB(i, i, 0xFF00FF);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(img, "jpeg", out);
        return out.toByteArray();
    }

    private static byte[] corruptMiddle(byte[] src) {
        byte[] b = src.clone();
        for (int i = b.length / 2; i < Math.min(b.length - 12, b.length / 2 + 16); i++) b[i] = (byte) 0xAB;
        return b;
    }

    /** PNG chỉ có chữ ký + IHDR (CRC đúng) khai báo 100000×100000 – không cấp phát gì cũng phải bị từ chối. */
    static byte[] hugeDeclaredPng() {
        ByteBuffer ihdr = ByteBuffer.allocate(17);
        ihdr.put("IHDR".getBytes(StandardCharsets.US_ASCII)).putInt(100_000).putInt(100_000)
                .put((byte) 8).put((byte) 2).put((byte) 0).put((byte) 0).put((byte) 0);
        CRC32 crc = new CRC32();
        crc.update(ihdr.array());
        ByteBuffer out = ByteBuffer.allocate(8 + 4 + 17 + 4);
        out.put(new byte[]{(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A})
                .putInt(13).put(ihdr.array()).putInt((int) crc.getValue());
        return out.array();
    }
}
