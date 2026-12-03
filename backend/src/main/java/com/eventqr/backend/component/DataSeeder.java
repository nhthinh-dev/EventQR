package com.eventqr.backend.component;

import com.eventqr.backend.entity.User;
import com.eventqr.backend.entity.enums.Role;
import com.eventqr.backend.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.Optional;

/**
 * Khởi tạo / kiểm tra tài khoản ADMIN khi ứng dụng khởi động (trước khi web server nhận request).
 *
 * <ul>
 *   <li>Mật khẩu ban đầu lấy từ {@code app.admin.initial-password} (ADMIN_INITIAL_PASSWORD);
 *       không bao giờ ghi mật khẩu ra log.</li>
 *   <li>{@code app.admin.require-bootstrap=true} (mặc định, tắt ở dev): DB chưa có ADMIN nào mà không cấu hình
 *       mật khẩu → dừng khởi động, không phục vụ một hệ thống không có quản trị viên.</li>
 *   <li>Email admin đã thuộc một tài khoản KHÔNG phải ADMIN → dừng khởi động (không âm thầm bỏ qua).</li>
 *   <li>{@code app.admin.forbid-default-password=true} (mặc định, tắt ở dev): admin vẫn dùng mật khẩu
 *       demo cũ "admin123" → dừng khởi động, buộc xoay mật khẩu trước khi chạy prod.</li>
 *   <li>Xoay mật khẩu được hỗ trợ: đặt ADMIN_INITIAL_PASSWORD + ADMIN_RESET_PASSWORD=true cho MỘT lần khởi động.</li>
 * </ul>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DataSeeder implements SmartInitializingSingleton {

    /** Mật khẩu demo của các bản trước – bị cấm ở môi trường không phải dev. */
    static final String LEGACY_DEFAULT_PASSWORD = "admin123";

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    @Value("${app.admin.email:admin@gmail.com}")
    private String adminEmail;

    @Value("${app.admin.initial-password:}")
    private String initialPassword;

    @Value("${app.admin.reset-password:false}")
    private boolean resetPassword;

    @Value("${app.admin.require-bootstrap:true}")
    private boolean requireBootstrap;

    @Value("${app.admin.forbid-default-password:true}")
    private boolean forbidDefaultPassword;

    /**
     * Chạy sau khi mọi singleton đã sẵn sàng nhưng TRƯỚC khi web server mở cổng:
     * nếu cấu hình admin không an toàn thì ứng dụng dừng trước khi nhận bất kỳ request nào.
     */
    @Override
    public void afterSingletonsInstantiated() {
        run();
    }

    public void run() {
        if (forbidDefaultPassword && LEGACY_DEFAULT_PASSWORD.equals(initialPassword)) {
            throw new IllegalStateException("ADMIN_INITIAL_PASSWORD không được là mật khẩu demo mặc định.");
        }
        Optional<User> existing = userRepository.findByEmail(adminEmail);
        if (existing.isPresent()) {
            handleExistingAccount(existing.get());
            return;
        }

        if (userRepository.existsByRole(Role.ADMIN)) {
            return; // đã có quản trị viên khác → không tạo thêm
        }

        if (!StringUtils.hasText(initialPassword)) {
            if (requireBootstrap) {
                throw new IllegalStateException("CSDL chưa có tài khoản ADMIN. Đặt ADMIN_INITIAL_PASSWORD "
                        + "(và tùy chọn ADMIN_EMAIL) cho lần khởi động đầu tiên.");
            }
            log.warn("Chưa có tài khoản ADMIN và không cấu hình ADMIN_INITIAL_PASSWORD → bỏ qua việc tạo admin.");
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

    private void handleExistingAccount(User user) {
        if (user.getRole() != Role.ADMIN) {
            throw new IllegalStateException("Email quản trị " + adminEmail + " đã thuộc một tài khoản "
                    + user.getRole() + ". Hãy đặt ADMIN_EMAIL khác hoặc xử lý tài khoản này trước khi khởi động.");
        }

        if (resetPassword) {
            if (!StringUtils.hasText(initialPassword)) {
                throw new IllegalStateException("ADMIN_RESET_PASSWORD=true nhưng chưa đặt ADMIN_INITIAL_PASSWORD.");
            }
            user.setPassword(passwordEncoder.encode(initialPassword));
            userRepository.save(user);
            log.warn("Đã xoay mật khẩu tài khoản ADMIN {} theo ADMIN_INITIAL_PASSWORD. "
                    + "Hãy gỡ ADMIN_RESET_PASSWORD khỏi cấu hình.", adminEmail);
            return;
        }

        if (forbidDefaultPassword && passwordEncoder.matches(LEGACY_DEFAULT_PASSWORD, user.getPassword())) {
            throw new IllegalStateException("Tài khoản ADMIN " + adminEmail + " vẫn dùng mật khẩu demo mặc định. "
                    + "Đặt ADMIN_INITIAL_PASSWORD=<mật khẩu mới> và ADMIN_RESET_PASSWORD=true cho một lần khởi động "
                    + "để xoay mật khẩu.");
        }
    }
}
