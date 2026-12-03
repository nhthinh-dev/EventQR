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
        // Không phân biệt hoa/thường: trên Windows (classpath dạng thư mục) profile "DEV" vẫn nạp application-dev.properties
        List<String> active = Arrays.stream(activeProfiles)
                .map(p -> p == null ? "" : p.trim().toLowerCase(Locale.ROOT))
                .toList();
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
