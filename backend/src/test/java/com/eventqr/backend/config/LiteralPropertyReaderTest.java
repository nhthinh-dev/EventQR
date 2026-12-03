package com.eventqr.backend.config;

import com.eventqr.backend.component.DataSeeder;
import com.eventqr.backend.entity.User;
import com.eventqr.backend.entity.enums.Role;
import com.eventqr.backend.repository.UserRepository;
import com.eventqr.backend.security.CustomUserDetails;
import com.eventqr.backend.security.JwtUtil;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.jdbc.DataSourceProperties;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** Phase 0 – bí mật (mật khẩu admin, mật khẩu DB, khóa JWT) được đọc NGUYÊN VĂN: không #{...}, không ${...}. */
class LiteralPropertyReaderTest {

    private static final String TRICKY = "P#{1+1}${x}w0rd!:}";
    /** Tên giống property source Spring Boot đặt cho classpath:application.properties. */
    private static final String BUNDLED =
            "Config resource '" + LiteralPropertyReader.BUNDLED_CONFIG_MARKER + ".properties]' via location 'optional:classpath:/'";

    /** bundled = các bí danh trong application.properties; operator = biến môi trường / secrets.properties. */
    private static StandardEnvironment env(Map<String, Object> bundled, Map<String, Object> operator) {
        StandardEnvironment env = new StandardEnvironment();
        env.getPropertySources().addFirst(new MapPropertySource("operator", operator));
        env.getPropertySources().addLast(new MapPropertySource(BUNDLED, bundled));
        return env;
    }

    private static StandardEnvironment aliasTo(String key, String alias, String value) {
        return env(Map.of(key, "${" + alias + ":}"), value == null ? Map.of() : Map.of(alias, value));
    }

    @Test
    void followsBundledAliasAndKeepsTargetLiteral() {
        StandardEnvironment e = aliasTo("app.admin.initial-password", "ADMIN_INITIAL_PASSWORD_TEST", TRICKY);
        assertThat(LiteralPropertyReader.read(e, "app.admin.initial-password")).isEqualTo(TRICKY);
    }

    @Test
    void targetThatLooksLikeAPlaceholderIsNotFollowed() {
        Map<String, Object> op = new HashMap<>();
        op.put("ADMIN_INITIAL_PASSWORD_TEST", "${OTHER_SECRET}");
        op.put("OTHER_SECRET", "khac-han");
        StandardEnvironment e = env(Map.of("app.admin.initial-password", "${ADMIN_INITIAL_PASSWORD_TEST:}"), op);
        assertThat(LiteralPropertyReader.read(e, "app.admin.initial-password")).isEqualTo("${OTHER_SECRET}");
        assertThat(LiteralPropertyReader.read(aliasTo("k", "A", "${KHONG_TON_TAI:}"), "k"))
                .isEqualTo("${KHONG_TON_TAI:}");
    }

    @Test
    void operatorValueIsAlwaysLiteralEvenIfItLooksLikeAReference() {
        Map<String, Object> op = new HashMap<>();
        op.put("spring.datasource.password", "${OTHER_SECRET}");
        op.put("OTHER_SECRET", "khac-han");
        assertThat(LiteralPropertyReader.read(env(Map.of(), op), "spring.datasource.password"))
                .isEqualTo("${OTHER_SECRET}");
    }

    @Test
    void usesAliasDefaultWhenTargetIsAbsentAndNullWhenKeyIsAbsent() {
        Map<String, Object> bundled = new HashMap<>();
        bundled.put("a", "${KHONG_TON_TAI_123:}");
        bundled.put("b", "${KHONG_TON_TAI_123:mac#{dinh}}");
        bundled.put("c", "${KHONG_TON_TAI_123}");
        StandardEnvironment e = env(bundled, Map.of());
        assertThat(LiteralPropertyReader.read(e, "a")).isEmpty();
        assertThat(LiteralPropertyReader.read(e, "b")).isEqualTo("mac#{dinh}");
        assertThat(LiteralPropertyReader.find(e, "c")).isNull();
        assertThat(LiteralPropertyReader.find(e, "khong.co")).isNull();
        assertThat(LiteralPropertyReader.read(e, "khong.co")).isEmpty();
    }

    @Test
    void directLiteralWithExpressionMarkersIsNotEvaluated() {
        StandardEnvironment e = env(Map.of("app.admin.initial-password", "#{T(java.lang.System).exit(1)}"), Map.of());
        assertThat(LiteralPropertyReader.read(e, "app.admin.initial-password"))
                .isEqualTo("#{T(java.lang.System).exit(1)}");
    }

    private static StandardEnvironment dataSourceEnv(String user, String password) {
        Map<String, Object> bundled = new HashMap<>();
        bundled.put("spring.datasource.username", "${DB_USERNAME}");
        bundled.put("spring.datasource.password", "${DB_PASSWORD}");
        Map<String, Object> op = new HashMap<>();
        op.put("DB_USERNAME", user);
        op.put("DB_PASSWORD", password);
        return env(bundled, op);
    }

    private static DataSourceProperties bindDataSource(StandardEnvironment env) {
        // Đúng cơ chế Spring Boot dùng để bind DataSourceProperties (ConfigurationPropertySources + placeholder)
        return Binder.get(env).bind("spring.datasource", DataSourceProperties.class).get();
    }

    @Test
    void dataSourceCredentialsAreBoundVerbatimEvenWhenSelfReferencing() {
        // ${DB_PASSWORD} bên trong chính DB_PASSWORD: không xử lý thì binder báo tham chiếu vòng và dừng khởi động
        String selfRef = "x${DB_PASSWORD}" + TRICKY;
        assertThatThrownBy(() -> bindDataSource(dataSourceEnv("app", selfRef)));

        StandardEnvironment env = dataSourceEnv("app${u}", selfRef);
        new LiteralDataSourceCredentials().postProcessEnvironment(env, null);
        DataSourceProperties props = bindDataSource(env);

        assertThat(props.getUsername()).isEqualTo("app${u}");
        assertThat(props.getPassword()).isEqualTo(selfRef);
        assertThat(env.getProperty("spring.datasource.password")).isEqualTo(selfRef);
    }

    @Test
    void dataSourcePostProcessorIsIdempotentAndSkipsMissingCredentials() {
        StandardEnvironment env = dataSourceEnv("app", TRICKY);
        LiteralDataSourceCredentials post = new LiteralDataSourceCredentials();
        post.postProcessEnvironment(env, null);
        post.postProcessEnvironment(env, null);                // chạy lại không bọc lồng giá trị
        assertThat(bindDataSource(env).getPassword()).isEqualTo(TRICKY);

        StandardEnvironment none = env(Map.of("spring.datasource.password", "${KHONG_TON_TAI_DB}"), Map.of());
        post.postProcessEnvironment(none, null);
        assertThat(none.getPropertySources().contains(LiteralDataSourceCredentials.SOURCE_NAME)).isFalse();
    }

    @Test
    void jwtSecretIsUsedVerbatim() {
        String secret = "#{'a'}${b}" + "s".repeat(40);
        JwtUtil fromSpring = new JwtUtil(aliasTo("app.jwt.secret", "JWT_SECRET", secret), 600_000L);
        JwtUtil literal = new JwtUtil(secret, 600_000L);
        User u = User.builder().id(1L).email("a@example.com").role(Role.USER)
                .password("$2a$04$hash").isActive(true).build();

        String token = fromSpring.generateToken(new CustomUserDetails(u));

        assertThat(literal.validateToken(token)).isTrue();      // cùng khóa ký ⇔ khóa được đọc nguyên văn
    }

    @Test
    void dataSeederBootstrapsWithPunctuationIntact() {
        BCryptPasswordEncoder encoder = new BCryptPasswordEncoder(4);
        UserRepository repo = mock(UserRepository.class);
        when(repo.findByEmail(any())).thenReturn(Optional.empty());
        when(repo.existsByRole(Role.ADMIN)).thenReturn(false);
        when(repo.findByRole(Role.ADMIN)).thenReturn(List.of());

        DataSeeder seeder = new DataSeeder(repo, encoder);
        ReflectionTestUtils.setField(seeder, "environment",
                aliasTo("app.admin.initial-password", "ADMIN_INITIAL_PASSWORD_TEST", TRICKY));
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

        DataSeeder seeder = new DataSeeder(repo, encoder);
        ReflectionTestUtils.setField(seeder, "environment",
                aliasTo("app.admin.initial-password", "ADMIN_INITIAL_PASSWORD_TEST", TRICKY));
        ReflectionTestUtils.setField(seeder, "adminEmail", "admin@example.com");
        ReflectionTestUtils.setField(seeder, "resetPassword", true);
        ReflectionTestUtils.setField(seeder, "requireBootstrap", true);
        ReflectionTestUtils.setField(seeder, "forbidDefaultPassword", true);

        seeder.afterSingletonsInstantiated();

        verify(repo).updatePassword(eq(3L), argThat(h -> encoder.matches(TRICKY, h)));
    }
}
