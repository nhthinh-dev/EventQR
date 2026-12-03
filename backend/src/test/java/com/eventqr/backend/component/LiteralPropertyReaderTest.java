package com.eventqr.backend.component;

import com.eventqr.backend.entity.User;
import com.eventqr.backend.entity.enums.Role;
import com.eventqr.backend.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** Phase 0 – mật khẩu admin được đọc NGUYÊN VĂN: không đánh giá #{...}, không thay ${...}. */
class LiteralPropertyReaderTest {

    private static final String TRICKY = "P#{1+1}${x}w0rd!:}";

    private static StandardEnvironment env(Map<String, Object> props) {
        StandardEnvironment env = new StandardEnvironment();
        env.getPropertySources().addFirst(new MapPropertySource("test", props));
        return env;
    }

    @Test
    void followsWholeReferenceAndKeepsTargetLiteral() {
        Map<String, Object> p = new HashMap<>();
        p.put("app.admin.initial-password", "${ADMIN_INITIAL_PASSWORD_TEST:}");
        p.put("ADMIN_INITIAL_PASSWORD_TEST", TRICKY);
        assertThat(LiteralPropertyReader.read(env(p), "app.admin.initial-password")).isEqualTo(TRICKY);
    }

    @Test
    void usesDefaultWhenReferenceTargetIsAbsentAndEmptyWhenKeyIsAbsent() {
        Map<String, Object> p = new HashMap<>();
        p.put("a", "${KHONG_TON_TAI_123:}");
        p.put("b", "${KHONG_TON_TAI_123:admin123}");
        assertThat(LiteralPropertyReader.read(env(p), "a")).isEmpty();
        assertThat(LiteralPropertyReader.read(env(p), "b")).isEqualTo("admin123");
        assertThat(LiteralPropertyReader.read(env(p), "khong.co")).isEmpty();
    }

    @Test
    void directLiteralWithExpressionMarkersIsNotEvaluated() {
        Map<String, Object> p = new HashMap<>();
        p.put("app.admin.initial-password", "#{T(java.lang.System).exit(1)}");
        assertThat(LiteralPropertyReader.read(env(p), "app.admin.initial-password"))
                .isEqualTo("#{T(java.lang.System).exit(1)}");
    }

    @Test
    void dataSeederBootstrapsWithPunctuationIntact() {
        BCryptPasswordEncoder encoder = new BCryptPasswordEncoder(4);
        UserRepository repo = mock(UserRepository.class);
        when(repo.findByEmail(any())).thenReturn(Optional.empty());
        when(repo.existsByRole(Role.ADMIN)).thenReturn(false);
        when(repo.findByRole(Role.ADMIN)).thenReturn(List.of());

        Map<String, Object> p = new HashMap<>();
        p.put("app.admin.initial-password", "${ADMIN_INITIAL_PASSWORD_TEST:}");
        p.put("ADMIN_INITIAL_PASSWORD_TEST", TRICKY);
        DataSeeder seeder = new DataSeeder(repo, encoder);
        ReflectionTestUtils.setField(seeder, "environment", env(p));
        ReflectionTestUtils.setField(seeder, "adminEmail", "admin@example.com");
        ReflectionTestUtils.setField(seeder, "requireBootstrap", true);
        ReflectionTestUtils.setField(seeder, "forbidDefaultPassword", true);

        seeder.afterSingletonsInstantiated();

        verify(repo).save(argThat((User u) -> encoder.matches(TRICKY, u.getPassword())));
    }

    @Test
    void dataSeederResetKeepsPunctuationIntact() {
        BCryptPasswordEncoder encoder = new BCryptPasswordEncoder(4);
        UserRepository repo = mock(UserRepository.class);
        User admin = User.builder().id(3L).email("admin@example.com").role(Role.ADMIN)
                .password(encoder.encode("Old-Pass-123")).isActive(true).build();
        when(repo.findByEmail("admin@example.com")).thenReturn(Optional.of(admin));
        when(repo.existsByRole(Role.ADMIN)).thenReturn(true);
        when(repo.findByRole(Role.ADMIN)).thenReturn(List.of(admin));

        Map<String, Object> p = new HashMap<>();
        p.put("app.admin.initial-password", "${ADMIN_INITIAL_PASSWORD_TEST:}");
        p.put("ADMIN_INITIAL_PASSWORD_TEST", TRICKY);
        DataSeeder seeder = new DataSeeder(repo, encoder);
        ReflectionTestUtils.setField(seeder, "environment", env(p));
        ReflectionTestUtils.setField(seeder, "adminEmail", "admin@example.com");
        ReflectionTestUtils.setField(seeder, "resetPassword", true);
        ReflectionTestUtils.setField(seeder, "requireBootstrap", true);
        ReflectionTestUtils.setField(seeder, "forbidDefaultPassword", true);

        seeder.afterSingletonsInstantiated();

        verify(repo).updatePassword(eq(3L), argThat(h -> encoder.matches(TRICKY, h)));
    }
}
