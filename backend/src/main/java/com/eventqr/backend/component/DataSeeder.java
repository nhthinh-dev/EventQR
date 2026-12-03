package com.eventqr.backend.component;

import com.eventqr.backend.entity.User;
import com.eventqr.backend.entity.enums.Role;
import com.eventqr.backend.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/**
 * Tạo tài khoản ADMIN ban đầu nếu chưa có.
 *
 * <ul>
 *   <li>Mật khẩu lấy từ {@code app.admin.initial-password} (biến môi trường ADMIN_INITIAL_PASSWORD).</li>
 *   <li>Nếu không cấu hình mật khẩu → KHÔNG tạo admin (mặc định ở profile prod), tránh tài khoản có
 *       mật khẩu công khai.</li>
 *   <li>Không bao giờ ghi mật khẩu ra log.</li>
 * </ul>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DataSeeder implements CommandLineRunner {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    @Value("${app.admin.email:admin@gmail.com}")
    private String adminEmail;

    @Value("${app.admin.initial-password:}")
    private String initialPassword;

    @Override
    public void run(String... args) {
        if (userRepository.existsByEmail(adminEmail)) {
            return;
        }
        if (!StringUtils.hasText(initialPassword)) {
            log.warn("Chưa có tài khoản ADMIN và không cấu hình app.admin.initial-password "
                    + "(ADMIN_INITIAL_PASSWORD) → bỏ qua việc tạo admin.");
            return;
        }
        User admin = User.builder()
                .name("Quản trị viên Hệ thống")
                .email(adminEmail)
                .password(passwordEncoder.encode(initialPassword))
                .role(Role.ADMIN)
                .isActive(true)
                .build();
        userRepository.save(admin);
        log.info("Đã tạo tài khoản ADMIN {} với mật khẩu ban đầu được cấu hình. Hãy đổi mật khẩu sau khi đăng nhập.",
                adminEmail);
    }
}
