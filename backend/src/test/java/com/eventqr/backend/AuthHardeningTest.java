package com.eventqr.backend;

import com.eventqr.backend.config.LiteralPropertyReader;
import com.eventqr.backend.entity.User;
import com.eventqr.backend.repository.UserRepository;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Phase 3 – BCrypt 12, JWT thu hồi được (logout / khóa / đổi mật khẩu), chống brute-force, chống dò email. */
class AuthHardeningTest extends RegressionTestSupport {

    private static final AtomicInteger IP_SEQ = new AtomicInteger(1);

    @Autowired UserRepository userRepository;
    @Autowired ConfigurableEnvironment env;

    /** Mỗi kịch bản brute-force dùng IP riêng để không ảnh hưởng hạn mức của test khác. */
    private static String freshIp() {
        int n = IP_SEQ.getAndIncrement();
        return "10.77." + (n / 250) + "." + (n % 250 + 1);
    }

    private static RequestPostProcessor from(String ip) {
        return r -> {
            r.setRemoteAddr(ip);
            return r;
        };
    }

    private MockHttpServletRequestBuilder loginReq(String email, String pwd) throws Exception {
        return post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(json(Map.of("email", email, "password", pwd)));
    }

    private String registerUser(String email) throws Exception {
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("name", "Auth", "email", email, "password", STRONG_PASSWORD))))
                .andExpect(status().isCreated());
        return email.trim().toLowerCase();
    }

    @Test
    void tamperedForeignAndExpiredTokensAreRejected() throws Exception {
        String token = newUserToken();
        mvc.perform(auth(get("/api/users/me"), token)).andExpect(status().isOk());
        char last = token.charAt(token.length() - 5);
        String tampered = token.substring(0, token.length() - 5) + (last == 'A' ? 'B' : 'A') + token.substring(token.length() - 4);
        mvc.perform(auth(get("/api/users/me"), tampered)).andExpect(status().isUnauthorized());
        mvc.perform(auth(get("/api/users/me"), "khong.phai.jwt")).andExpect(status().isUnauthorized());

        String secret = LiteralPropertyReader.read(env, "app.jwt.secret");
        String expired = Jwts.builder().issuer("eventqr-api").subject(ADMIN_EMAIL)
                .issuedAt(new Date(System.currentTimeMillis() - 120_000))
                .expiration(new Date(System.currentTimeMillis() - 60_000))
                .signWith(Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8))).compact();
        mvc.perform(auth(get("/api/users/me"), expired)).andExpect(status().isUnauthorized());
        // Ký đúng khóa nhưng sai issuer / không có claim tv & pst → vẫn từ chối
        String noClaims = Jwts.builder().issuer("eventqr-api").subject(ADMIN_EMAIL)
                .expiration(new Date(System.currentTimeMillis() + 60_000))
                .signWith(Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8))).compact();
        mvc.perform(auth(get("/api/users/me"), noClaims)).andExpect(status().isUnauthorized());
    }

    @Test
    void logoutRevokesTokenAndRequiresAuthentication() throws Exception {
        mvc.perform(post("/api/auth/logout")).andExpect(status().isUnauthorized());
        mvc.perform(auth(post("/api/auth/logout"), "rac")).andExpect(status().isUnauthorized());

        String email = registerUser(uniqueEmail("logout"));
        String t1 = login(email, STRONG_PASSWORD);
        String t2 = login(email, STRONG_PASSWORD);           // thiết bị thứ hai
        mvc.perform(auth(post("/api/auth/logout"), t1)).andExpect(status().isNoContent());
        mvc.perform(auth(get("/api/users/me"), t1)).andExpect(status().isUnauthorized());
        mvc.perform(auth(get("/api/users/me"), t2)).andExpect(status().isUnauthorized());   // đăng xuất mọi thiết bị
        mvc.perform(auth(get("/api/users/me"), login(email, STRONG_PASSWORD))).andExpect(status().isOk());
    }

    @Test
    void lockingUserKicksActiveSessionAndUnlockDoesNotRevive() throws Exception {
        String admin = adminToken();
        String email = registerUser(uniqueEmail("lock"));
        String token = login(email, STRONG_PASSWORD);
        long id = userRepository.findByEmail(email).orElseThrow().getId();

        mvc.perform(auth(post("/api/admin/users/" + id + "/toggle-lock"), admin)).andExpect(status().isNoContent());
        mvc.perform(auth(get("/api/users/me"), token)).andExpect(status().isUnauthorized());
        // Bị khóa: mật khẩu sai → INVALID_CREDENTIALS (không lộ trạng thái), mật khẩu đúng → ACCOUNT_LOCKED
        mvc.perform(loginReq(email, "SaiMatKhau1").with(from(freshIp())))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.errorCode").value("INVALID_CREDENTIALS"));
        mvc.perform(loginReq(email, STRONG_PASSWORD).with(from(freshIp())))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.errorCode").value("ACCOUNT_LOCKED"));

        mvc.perform(auth(post("/api/admin/users/" + id + "/toggle-lock"), admin)).andExpect(status().isNoContent());
        mvc.perform(auth(get("/api/users/me"), token)).andExpect(status().isUnauthorized());   // token cũ không sống lại
        mvc.perform(auth(get("/api/users/me"), login(email, STRONG_PASSWORD))).andExpect(status().isOk());
    }

    @Test
    void unknownEmailAndWrongPasswordLookIdentical() throws Exception {
        String email = registerUser(uniqueEmail("enum"));
        String ip = freshIp();
        String a = mvc.perform(loginReq(email, "SaiMatKhau1").with(from(ip))).andExpect(status().isUnauthorized())
                .andReturn().getResponse().getContentAsString();
        String b = mvc.perform(loginReq(uniqueEmail("khongco"), "SaiMatKhau1").with(from(ip))).andExpect(status().isUnauthorized())
                .andReturn().getResponse().getContentAsString();
        assertThat(om.readTree(a).get("errorCode")).isEqualTo(om.readTree(b).get("errorCode"));
        assertThat(om.readTree(a).get("message")).isEqualTo(om.readTree(b).get("message"));
        // SQL injection trong email: bị chặn bởi @Email / truy vấn có tham số
        mvc.perform(loginReq("' OR 1=1 --", "x").with(from(ip))).andExpect(status().isBadRequest());
        mvc.perform(loginReq("a@b.vn' OR '1'='1", "' OR '1'='1").with(from(ip)))
                .andExpect(status().is4xxClientError());
    }

    @Test
    void emailIsCaseInsensitive() throws Exception {
        String raw = "MiXeD-" + System.nanoTime() + "@Test.VN";
        registerUser(raw);
        assertThat(userRepository.findByEmail(raw.toLowerCase())).isPresent();
        mvc.perform(loginReq("  " + raw.toUpperCase() + " ", STRONG_PASSWORD)).andExpect(status().isOk());
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("name", "Trung", "email", raw.toUpperCase(), "password", STRONG_PASSWORD))))
                .andExpect(status().isConflict());
    }

    @Test
    void sixthWrongPasswordIsRateLimitedOnlyForThatEmailAndIp() throws Exception {
        String email = registerUser(uniqueEmail("brute"));
        String ip = freshIp();
        for (int i = 0; i < 5; i++) {
            mvc.perform(loginReq(email, "SaiMatKhau" + i).with(from(ip))).andExpect(status().isUnauthorized());
        }
        mvc.perform(loginReq(email, "SaiMatKhau9").with(from(ip)))
                .andExpect(status().isTooManyRequests()).andExpect(jsonPath("$.errorCode").value("TOO_MANY_ATTEMPTS"));
        mvc.perform(loginReq(email, STRONG_PASSWORD).with(from(ip))).andExpect(status().isTooManyRequests());
        // Kẻ tấn công không khóa được chủ tài khoản ở IP khác
        mvc.perform(loginReq(email, STRONG_PASSWORD).with(from(freshIp()))).andExpect(status().isOk());
    }

    @Test
    void parallelWrongPasswordsRunBcryptAtMostFiveTimes() throws Exception {
        String email = registerUser(uniqueEmail("para"));
        String ip = freshIp();
        ExecutorService pool = Executors.newFixedThreadPool(10);
        try {
            CountDownLatch start = new CountDownLatch(1);
            List<Future<Integer>> fs = new ArrayList<>();
            for (int i = 0; i < 10; i++) {
                Callable<Integer> c = () -> {
                    start.await();
                    return mvc.perform(loginReq(email, "SaiMatKhau1").with(from(ip))).andReturn().getResponse().getStatus();
                };
                fs.add(pool.submit(c));
            }
            start.countDown();
            List<Integer> codes = new ArrayList<>();
            for (Future<Integer> f : fs) codes.add(f.get());
            assertThat(codes).filteredOn(c -> c == 401).hasSize(5);
            assertThat(codes).filteredOn(c -> c == 429).hasSize(5);
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void passwordsUseBcrypt12AndLegacyHashesAreUpgradedOnLogin() throws Exception {
        String email = registerUser(uniqueEmail("bcrypt"));
        User u = userRepository.findByEmail(email).orElseThrow();
        assertThat(u.getPassword()).startsWith("$2a$12$");

        userRepository.updatePassword(u.getId(), new BCryptPasswordEncoder(10).encode(STRONG_PASSWORD));
        assertThat(userRepository.findByEmail(email).orElseThrow().getPassword()).startsWith("$2a$10$");
        String token = login(email, STRONG_PASSWORD);
        assertThat(userRepository.findByEmail(email).orElseThrow().getPassword()).startsWith("$2a$12$");
        mvc.perform(auth(get("/api/users/me"), token)).andExpect(status().isOk());   // token mang dấu vân tay hash MỚI
    }

    @Test
    void changePasswordRotatesSessionsAndEnforcesPolicy() throws Exception {
        String email = registerUser(uniqueEmail("chpw"));
        String old = login(email, STRONG_PASSWORD);
        String other = login(email, STRONG_PASSWORD);

        mvc.perform(auth(put("/api/users/me/password"), old).contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("currentPassword", "SaiMatKhau1", "newPassword", "MoiMoi12345"))))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errorCode").value("WRONG_PASSWORD"));
        mvc.perform(auth(put("/api/users/me/password"), old).contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("currentPassword", STRONG_PASSWORD, "newPassword", "yeu"))))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errorCode").value("WEAK_PASSWORD"));
        mvc.perform(auth(put("/api/users/me/password"), old).contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("currentPassword", STRONG_PASSWORD, "newPassword", STRONG_PASSWORD))))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errorCode").value("WEAK_PASSWORD"));

        String fresh = body(mvc.perform(auth(put("/api/users/me/password"), old).contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("currentPassword", STRONG_PASSWORD, "newPassword", "MoiMoi12345"))))
                .andExpect(status().isOk()).andReturn()).get("token").asText();

        mvc.perform(auth(get("/api/users/me"), old)).andExpect(status().isUnauthorized());
        mvc.perform(auth(get("/api/users/me"), other)).andExpect(status().isUnauthorized());
        mvc.perform(auth(get("/api/users/me"), fresh)).andExpect(status().isOk());
        mvc.perform(loginReq(email, STRONG_PASSWORD).with(from(freshIp()))).andExpect(status().isUnauthorized());
        login(email, "MoiMoi12345");
        mvc.perform(put("/api/users/me/password").contentType(MediaType.APPLICATION_JSON)
                .content(json(Map.of("currentPassword", "a", "newPassword", "b")))).andExpect(status().isUnauthorized());
    }
}
