package com.eventqr.backend.component;

import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.PropertySource;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Đọc một thuộc tính dưới dạng CHỮ THUẦN – dùng cho mật khẩu.
 *
 * <p>{@code @Value} và {@code Environment.getProperty} xử lý nội dung giá trị: {@code #{...}} bị đánh giá như
 * biểu thức SpEL, {@code ${...}} bị thay như placeholder. Một mật khẩu chứa các chuỗi đó sẽ bị đổi âm thầm,
 * hoặc làm lỗi khởi động với thông báo chứa nguyên mật khẩu. Lớp này lấy giá trị gốc từ các property source
 * (theo đúng thứ tự ưu tiên của Spring) và chỉ xử lý MỘT dạng duy nhất: cả giá trị là một tham chiếu
 * {@code ${TEN}} / {@code ${TEN:mac_dinh}} (vd. {@code app.admin.initial-password=${ADMIN_INITIAL_PASSWORD:}}).
 * Giá trị đích được trả về nguyên văn, không xử lý gì thêm.</p>
 */
final class LiteralPropertyReader {

    /** Toàn bộ giá trị là đúng một tham chiếu ${TEN} hoặc ${TEN:mac_dinh}. */
    private static final Pattern WHOLE_REFERENCE =
            Pattern.compile("^\\$\\{([A-Za-z0-9_.\\-\\[\\]]+)(?::(.*))?}$", Pattern.DOTALL);
    private static final int MAX_DEPTH = 5;

    private LiteralPropertyReader() {
    }

    /** Giá trị nguyên văn của {@code key}; chuỗi rỗng nếu không có. */
    static String read(ConfigurableEnvironment environment, String key) {
        Object raw = rawValue(environment, key);
        return raw == null ? "" : followReference(environment, raw.toString(), 0);
    }

    private static String followReference(ConfigurableEnvironment environment, String value, int depth) {
        Matcher m = WHOLE_REFERENCE.matcher(value);
        if (!m.matches() || depth >= MAX_DEPTH) {
            return value;                                     // chữ thuần: không đánh giá #{}, không thay ${}
        }
        Object target = rawValue(environment, m.group(1));
        if (target == null) {
            return m.group(2) == null ? "" : m.group(2);      // giá trị mặc định, cũng giữ nguyên văn
        }
        return followReference(environment, target.toString(), depth + 1);
    }

    private static Object rawValue(ConfigurableEnvironment environment, String key) {
        for (PropertySource<?> source : environment.getPropertySources()) {
            if ("configurationProperties".equals(source.getName())) {
                continue;                                     // lớp bao của Spring Boot, trùng nội dung các nguồn bên dưới
            }
            if (source.containsProperty(key)) {
                Object value = source.getProperty(key);
                if (value != null) {
                    return value;
                }
            }
        }
        return null;
    }
}
