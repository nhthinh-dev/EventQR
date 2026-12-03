package com.eventqr.backend.config;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.env.EnvironmentPostProcessor;
import org.springframework.core.Ordered;
import org.springframework.core.env.ConfigurableEnvironment;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * Chặn bật profile "prod" cùng lúc với profile nới lỏng ("dev", "test").
 *
 * <p>Khi bật đồng thời, các thuộc tính của dev (mật khẩu admin demo, tắt kiểm tra mật khẩu mặc định,
 * Swagger, show-sql…) KHÔNG bị application-prod.properties ghi đè → prod chạy với cấu hình demo.
 * Kiểm tra ở EnvironmentPostProcessor nên chạy trước khi tạo bất kỳ bean nào (DataSource, DataSeeder…),
 * kể cả khi bật lazy-initialization. Đăng ký trong META-INF/spring.factories.</p>
 */
public class ProfileSafetyGuard implements EnvironmentPostProcessor, Ordered {

    static final String PROD = "prod";
    static final List<String> RELAXED_PROFILES = List.of("dev", "test");

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
        assertSafe(effectiveProfiles(environment));
    }

    /** Không có profile active → Spring nạp cấu hình theo spring.profiles.default, nên phải kiểm tra danh sách đó. */
    static String[] effectiveProfiles(ConfigurableEnvironment environment) {
        String[] active = environment.getActiveProfiles();
        return active.length > 0 ? active : environment.getDefaultProfiles();
    }

    static void assertSafe(String... activeProfiles) {
        // Tên profile phải viết thường đúng chuẩn: "PROD" trong JAR / hệ thống tệp phân biệt hoa-thường KHÔNG nạp
        // application-prod.properties (chạy với cấu hình gốc: Swagger bật, ddl-auto=update), còn trên Windows
        // "DEV" lại nạp application-dev.properties → hành vi khác nhau theo môi trường, nên từ chối luôn.
        for (String profile : activeProfiles) {
            if (profile == null || !profile.equals(profile.trim().toLowerCase(Locale.ROOT))) {
                throw new IllegalStateException("Tên profile không hợp lệ: '" + profile
                        + "'. Chỉ dùng chữ thường, không khoảng trắng (vd. SPRING_PROFILES_ACTIVE=prod).");
            }
        }
        List<String> active = Arrays.asList(activeProfiles);
        if (!active.contains(PROD)) {
            return;
        }
        List<String> conflicts = RELAXED_PROFILES.stream().filter(active::contains).toList();
        if (!conflicts.isEmpty()) {
            throw new IllegalStateException("Không được bật profile 'prod' cùng với " + conflicts
                    + " (đang bật: " + active + "). Chỉ đặt SPRING_PROFILES_ACTIVE=prod.");
        }
    }

    /** Chạy sau ConfigDataEnvironmentPostProcessor để thấy cả profile khai báo trong file cấu hình. */
    @Override
    public int getOrder() {
        return Ordered.LOWEST_PRECEDENCE;
    }
}
