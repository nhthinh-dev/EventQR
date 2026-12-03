package com.eventqr.backend.config;

import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.PropertySource;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Đọc một thuộc tính bí mật (mật khẩu, khóa) dưới dạng CHỮ THUẦN.
 *
 * <p>{@code @Value} và việc bind {@code spring.datasource.*} đều xử lý nội dung giá trị: {@code ${...}} bị thay
 * như placeholder (đệ quy), {@code #{...}} trong {@code @Value} bị đánh giá như biểu thức SpEL. Một bí mật chứa
 * các chuỗi đó sẽ bị đổi âm thầm hoặc làm lỗi khởi động. Lớp này lấy giá trị gốc từ các property source theo
 * đúng thứ tự ưu tiên của Spring và chỉ xử lý MỘT trường hợp: giá trị lấy từ file cấu hình đóng gói sẵn
 * ({@code classpath:application*.properties}) là đúng một BÍ DANH {@code ${TEN}} / {@code ${TEN:mac_dinh}}
 * (vd. {@code spring.datasource.password=${DB_PASSWORD}}). Khi đó trả về giá trị gốc của {@code TEN} – hoặc
 * {@code mac_dinh} – NGUYÊN VĂN, không đi tiếp thêm tầng nào. Giá trị đến từ biến môi trường, tham số dòng
 * lệnh, secrets.properties… luôn được trả về nguyên văn, kể cả khi trông giống {@code ${...}}.</p>
 */
public final class LiteralPropertyReader {

    /** Toàn bộ giá trị là đúng một tham chiếu ${TEN} hoặc ${TEN:mac_dinh}. */
    private static final Pattern WHOLE_REFERENCE =
            Pattern.compile("^\\$\\{([A-Za-z0-9_.\\-\\[\\]]+)(?::(.*))?}$", Pattern.DOTALL);

    /**
     * Dấu hiệu trong tên property source của file {@code application*.properties} nằm trong CLASSPATH (đóng gói
     * cùng app): Spring Boot đặt "Config resource 'class path resource [application.properties]' via …",
     * {@code @PropertySource}/{@code @TestPropertySource} đặt "class path resource [application-test.properties]".
     */
    static final String BUNDLED_CONFIG_MARKER = "class path resource [application";

    private LiteralPropertyReader() {
    }

    /** Giá trị nguyên văn của {@code key}; chuỗi rỗng nếu không có. */
    public static String read(ConfigurableEnvironment environment, String key) {
        String value = find(environment, key);
        return value == null ? "" : value;
    }

    /** Giá trị nguyên văn của {@code key}; {@code null} nếu không nguồn nào khai báo khóa này. */
    public static String find(ConfigurableEnvironment environment, String key) {
        Raw raw = rawValue(environment, key);
        if (raw == null) {
            return null;
        }
        if (!raw.source.getName().contains(BUNDLED_CONFIG_MARKER)) {
            return raw.value;                                 // do người vận hành đặt: luôn nguyên văn
        }
        Matcher m = WHOLE_REFERENCE.matcher(raw.value);
        if (!m.matches()) {
            return raw.value;                                 // chữ thuần: không đánh giá #{}, không thay ${}
        }
        Raw target = rawValue(environment, m.group(1));      // chỉ MỘT tầng bí danh
        if (target != null) {
            return target.value;                              // nguyên văn, kể cả khi trông như ${...}
        }
        return m.group(2) == null ? null : m.group(2);        // giá trị mặc định, cũng nguyên văn
    }

    private record Raw(PropertySource<?> source, String value) {
    }

    private static Raw rawValue(ConfigurableEnvironment environment, String key) {
        for (PropertySource<?> source : environment.getPropertySources()) {
            if ("configurationProperties".equals(source.getName())) {
                continue;                                     // lớp bao của Spring Boot, trùng nội dung các nguồn bên dưới
            }
            Object value = source.getProperty(key);
            if (value != null) {
                return new Raw(source, value.toString());
            }
        }
        return null;
    }
}
