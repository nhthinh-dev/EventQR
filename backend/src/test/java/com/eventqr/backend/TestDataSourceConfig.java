package com.eventqr.backend;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.datasource.SimpleDriverDataSource;

import javax.sql.DataSource;

/**
 * DataSource do test tự tạo, trỏ cứng vào H2 in-memory.
 *
 * <p>Khi có bean DataSource, Spring Boot bỏ qua DataSourceAutoConfiguration, nên KHÔNG có thuộc tính
 * triển khai nào (spring.datasource.*, spring.datasource.hikari.* từ biến môi trường / file cấu hình)
 * có thể chuyển hướng kết nối sang CSDL thật trước khi Hibernate chạy create-drop.</p>
 */
@TestConfiguration(proxyBeanMethods = false)
public class TestDataSourceConfig {

    static final String URL = "jdbc:h2:mem:eventqr;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1;LOCK_TIMEOUT=10000";

    @Bean
    @Primary
    public DataSource testDataSource() {
        return new SimpleDriverDataSource(new org.h2.Driver(), URL, "sa", "");
    }
}
