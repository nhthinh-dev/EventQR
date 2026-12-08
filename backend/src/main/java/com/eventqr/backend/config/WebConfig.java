package com.eventqr.backend.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.nio.file.Path;
import java.nio.file.Paths;

@Configuration
public class WebConfig implements WebMvcConfigurer {

    @Value("${app.upload.dir}")
    private String uploadDir;

    /**
     * CHỈ phục vụ tĩnh ảnh sự kiện. File còn sót ở gốc uploads/ (kể cả ảnh check-in cũ nếu migration dừng giữa
     * chừng) không bao giờ được phục vụ công khai; ảnh check-in đi qua /api/files/checkins/** có kiểm tra quyền.
     */
    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        Path eventsDir = Paths.get(uploadDir, "events").toAbsolutePath().normalize();
        registry.addResourceHandler("/uploads/events/**")
                .addResourceLocations(withSlash(eventsDir.toUri().toString()));
    }

    /** Path.toUri() chỉ thêm "/" cuối khi thư mục ĐÃ tồn tại; thiếu "/" thì Spring coi là file, không phục vụ gì. */
    private static String withSlash(String uri) {
        return uri.endsWith("/") ? uri : uri + "/";
    }
}
