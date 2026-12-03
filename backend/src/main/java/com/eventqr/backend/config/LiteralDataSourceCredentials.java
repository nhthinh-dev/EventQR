package com.eventqr.backend.config;

import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.boot.autoconfigure.jdbc.DataSourceProperties;
import org.springframework.context.EnvironmentAware;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

/**
 * Đưa DB_USERNAME / DB_PASSWORD tới JDBC NGUYÊN VĂN.
 *
 * <p>Spring Boot thay {@code ${...}} (đệ quy) khi bind {@code spring.datasource.*}: một mật khẩu MySQL hợp lệ
 * như {@code Ab${x}9} sẽ bị đổi trước khi tới driver và app không kết nối được. Sau khi bind xong, ghi đè hai
 * trường này bằng giá trị đọc qua {@link LiteralPropertyReader} (Hikari được dựng từ DataSourceProperties nên
 * nhận đúng giá trị này).</p>
 */
@Component
public class LiteralDataSourceCredentials implements BeanPostProcessor, EnvironmentAware {

    private ConfigurableEnvironment environment;

    @Override
    public void setEnvironment(Environment environment) {
        this.environment = environment instanceof ConfigurableEnvironment c ? c : null;
    }

    @Override
    public Object postProcessAfterInitialization(Object bean, String beanName) {
        if (bean instanceof DataSourceProperties props && environment != null) {
            String username = LiteralPropertyReader.find(environment, "spring.datasource.username");
            String password = LiteralPropertyReader.find(environment, "spring.datasource.password");
            if (username != null) {
                props.setUsername(username);
            }
            if (password != null) {
                props.setPassword(password);
            }
        }
        return bean;
    }
}
