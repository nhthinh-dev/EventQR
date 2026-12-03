package com.eventqr.backend;

import com.eventqr.backend.entity.User;
import com.eventqr.backend.repository.UserRepository;
import com.eventqr.backend.security.JwtUtil;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Phase 0 – xoay mật khẩu (ADMIN_RESET_PASSWORD hoặc đổi mật khẩu) phải chấm dứt các phiên cũ. */
class PasswordRotationSessionTest extends RegressionTestSupport {

    @Autowired private UserRepository userRepository;
    @Autowired private PasswordEncoder passwordEncoder;

    @Test
    void changingPasswordInvalidatesPreviouslyIssuedTokens() throws Exception {
        String email = uniqueEmail("rot");
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("name", "Xoay MK", "email", email, "password", STRONG_PASSWORD))))
                .andExpect(status().isCreated());
        String oldToken = login(email, STRONG_PASSWORD);
        mvc.perform(auth(get("/api/users/me"), oldToken)).andExpect(status().isOk());

        // Mô phỏng DataSeeder.resetAdminPassword: chỉ cập nhật hash mật khẩu
        User user = userRepository.findByEmail(email).orElseThrow();
        user.setPassword(passwordEncoder.encode("N3w-Strong-Pass"));
        userRepository.save(user);

        mvc.perform(auth(get("/api/users/me"), oldToken)).andExpect(status().isUnauthorized());
        String newToken = login(email, "N3w-Strong-Pass");
        mvc.perform(auth(get("/api/users/me"), newToken)).andExpect(status().isOk());
    }

    @Test
    void tokenWithoutPasswordStampIsRejected() {
        String secret = "y".repeat(48);
        JwtUtil jwtUtil = new JwtUtil(secret, 60_000L);
        String legacy = Jwts.builder().subject("a@test.vn")
                .issuedAt(new Date()).expiration(new Date(System.currentTimeMillis() + 60_000L))
                .signWith(Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8))).compact();
        assertThat(jwtUtil.validateToken(legacy)).isTrue();
        assertThat(jwtUtil.isPasswordStampValid(legacy, "$2a$10$anyhash")).isFalse();
    }
}
