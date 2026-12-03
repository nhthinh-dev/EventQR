package com.eventqr.backend.config;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.env.EnvironmentPostProcessor;
import org.springframework.core.Ordered;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Đưa DB_USERNAME / DB_PASSWORD tới JDBC NGUYÊN VĂN.
 *
 * <p>Spring Boot thay {@code ${...}} (đệ quy) khi bind {@code spring.datasource.*}: một mật khẩu MySQL hợp lệ
 * như {@code Ab${x}9} sẽ bị đổi trước khi tới driver, còn {@code ${DB_PASSWORD}} làm binder báo tham chiếu vòng
 * và dừng khởi động. Bộ xử lý này chạy SAU khi các file cấu hình đã nạp (trước mọi bước bind), đọc giá trị gốc
 * qua {@link LiteralPropertyReader} và đặt lại hai khóa ở mức ưu tiên cao nhất dưới dạng {@link Literal}:
 * binder và {@code Environment.getProperty} chỉ xử lý placeholder trong giá trị kiểu {@code String}, còn đối
 * tượng khác được chuyển sang chuỗi bằng {@code toString()} – tức là nguyên văn.</p>
 */
public class LiteralDataSourceCredentials implements EnvironmentPostProcessor, Ordered {

    static final String SOURCE_NAME = "literalDataSourceCredentials";
    private static final String[] KEYS = {"spring.datasource.username", "spring.datasource.password"};

    /**
     * Không phải String → Spring không thay placeholder; là CharSequence → bộ chuyển đổi mặc định của Spring
     * (FallbackObjectToStringConverter) đổi sang String bằng {@code toString()}, tức là nguyên văn.
     */
    record Literal(String value) implements CharSequence {
        @Override
        public int length() {
            return value.length();
        }

        @Override
        public char charAt(int index) {
            return value.charAt(index);
        }

        @Override
        public CharSequence subSequence(int start, int end) {
            return value.subSequence(start, end);
        }

        @Override
        public String toString() {
            return value;
        }
    }

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
        environment.getPropertySources().remove(SOURCE_NAME);   // chạy lại (vd. context con) → đọc từ nguồn gốc
        Map<String, Object> literal = new LinkedHashMap<>();
        for (String key : KEYS) {
            String value = LiteralPropertyReader.find(environment, key);
            if (value != null) {
                literal.put(key, new Literal(value));
            }
        }
        if (!literal.isEmpty()) {
            environment.getPropertySources().addFirst(new MapPropertySource(SOURCE_NAME, literal));
        }
    }

    /** Sau ConfigDataEnvironmentPostProcessor (đã nạp application*.properties, secrets.properties). */
    @Override
    public int getOrder() {
        return Ordered.LOWEST_PRECEDENCE - 1;
    }
}
