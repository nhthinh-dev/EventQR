package com.eventqr.backend.component;

import com.eventqr.backend.config.LiteralPropertyReader;
import com.eventqr.backend.entity.User;
import com.eventqr.backend.entity.enums.Role;
import com.eventqr.backend.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.Optional;

/**
 * Khởi tạo / kiểm tra tài khoản ADMIN khi ứng dụng khởi động (trước khi web server nhận request).
 *
 * <ul>
 *   <li><b>Tạo mới</b>: chỉ khi CSDL chưa có ADMIN nào. Mật khẩu = {@code app.admin.initial-password}
 *       (ADMIN_INITIAL_PASSWORD), nếu trống thì dùng {@code app.admin.default-bootstrap-password}
 *       (chỉ có ở profile dev). Không có mật khẩu và {@code require-bootstrap=true} → dừng khởi động.</li>
 *   <li><b>Xoay mật khẩu</b>: {@code ADMIN_RESET_PASSWORD=true} + ADMIN_INITIAL_PASSWORD tường minh, áp dụng
 *       cho tài khoản {@code ADMIN_EMAIL}; không tìm thấy tài khoản đích → dừng khởi động.</li>
 *   <li><b>Chặn mật khẩu demo</b>: {@code forbid-default-password=true} → nếu BẤT KỲ ADMIN nào (kể cả đang bị
 *       khóa – vì có thể được mở khóa sau khi app đã chạy) còn dùng "admin123" thì dừng khởi động.</li>
 *   <li>Khi cần tạo/xoay mà email cấu hình thuộc tài khoản không phải ADMIN → dừng khởi động.
 *       Không bao giờ ghi mật khẩu ra log.</li>
 * </ul>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DataSeeder implements SmartInitializingSingleton {

    /** Mật khẩu demo của các bản trước – bị cấm ở môi trường không phải dev. */
    static final String LEGACY_DEFAULT_PASSWORD = "admin123";

    /** BCrypt chỉ dùng 72 byte đầu (UTF-8): phần dư bị bỏ qua âm thầm → mật khẩu dài hơn bị từ chối. */
    static final int BCRYPT_MAX_BYTES = 72;

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    @Value("${app.admin.email:admin@gmail.com}")
    private String adminEmail;

    /**
     * Mật khẩu do người vận hành đặt tường minh (ADMIN_INITIAL_PASSWORD). KHÔNG dùng @Value: mật khẩu chứa
     * {@code #{...}} / {@code ${...}} sẽ bị Spring đánh giá/thay thế – đọc nguyên văn qua LiteralPropertyReader.
     */
    private String initialPassword = "";

    /** Mật khẩu demo chỉ dùng để TẠO admin trên DB trống ở dev; không bao giờ dùng để reset. Đọc nguyên văn. */
    private String defaultBootstrapPassword = "";

    /** Có khi chạy trong Spring; test dựng DataSeeder trực tiếp thì đặt các trường mật khẩu bằng tay. */
    @Autowired(required = false)
    private ConfigurableEnvironment environment;

    @Value("${app.admin.reset-password:false}")
    private boolean resetPassword;

    @Value("${app.admin.require-bootstrap:true}")
    private boolean requireBootstrap;

    @Value("${app.admin.forbid-default-password:true}")
    private boolean forbidDefaultPassword;

    /**
     * Profile prod đang bật? Khi đó hai chốt chặn bên dưới LUÔN bật, bất kể thuộc tính nào (secrets.properties
     * dùng chung, biến môi trường…) cố đặt chúng về false – cờ nới lỏng chỉ có tác dụng ngoài prod.
     */
    @Value("#{environment.matchesProfiles('prod')}")
    private boolean prodProfileActive;

    private boolean forbidDefault() {
        return forbidDefaultPassword || prodProfileActive;
    }

    private boolean requireExplicitBootstrap() {
        return requireBootstrap || prodProfileActive;
    }

    @Override
    public void afterSingletonsInstantiated() {
        if (environment != null) {
            initialPassword = LiteralPropertyReader.read(environment, "app.admin.initial-password");
            defaultBootstrapPassword = LiteralPropertyReader.read(environment, "app.admin.default-bootstrap-password");
        }
        run();
    }

    public void run() {
        if (forbidDefault() && LEGACY_DEFAULT_PASSWORD.equals(initialPassword)) {
            throw new IllegalStateException("ADMIN_INITIAL_PASSWORD không được là mật khẩu demo mặc định.");
        }

        if (resetPassword) {
            resetAdminPassword(userRepository.findByEmail(adminEmail));
        } else if (!userRepository.existsByRole(Role.ADMIN)) {
            // Chỉ khi thật sự cần tạo admin mới kiểm tra trùng email; nếu đã có admin thì
            // ADMIN_EMAIL không được dùng tới nên không được chặn khởi động.
            Optional<User> owner = userRepository.findByEmail(adminEmail);
            if (owner.isEmpty()) {
                bootstrapAdmin();
            } else if (owner.get().getRole() != Role.ADMIN) {
                failEmailOwnedByNonAdmin(owner.get());
            }
        }

        if (forbidDefault()) {
            assertNoAdminUsesDemoPassword();
        }
    }

    private void resetAdminPassword(Optional<User> target) {
        // Không kiểm tra định dạng email ở đây: xoay mật khẩu áp dụng cho tài khoản ĐÃ có (tra theo email + kiểm tra
        // role bên dưới) – kể cả địa chỉ hợp lệ nhưng khác mẫu thường gặp như ops@localhost.
        if (!StringUtils.hasText(initialPassword)) {
            throw new IllegalStateException("ADMIN_RESET_PASSWORD=true nhưng chưa đặt ADMIN_INITIAL_PASSWORD tường minh.");
        }
        User admin = target.orElseThrow(() -> new IllegalStateException(
                "ADMIN_RESET_PASSWORD=true nhưng không tìm thấy tài khoản ADMIN " + adminEmail
                        + ". Kiểm tra lại ADMIN_EMAIL."));
        if (admin.getRole() != Role.ADMIN) {
            failEmailOwnedByNonAdmin(admin);
        }
        assertWithinBcryptLimit(initialPassword);
        // Mật khẩu "mới" vẫn khớp hash hiện tại (trùng hẳn, hoặc chỉ khác sau byte 72) → xoay vô nghĩa:
        // người biết mật khẩu cũ vẫn đăng nhập được. Từ chối thay vì báo thành công.
        if (passwordEncoder.matches(initialPassword, admin.getPassword())) {
            throw new IllegalStateException("ADMIN_INITIAL_PASSWORD trùng mật khẩu hiện tại của " + adminEmail
                    + " → không xoay được. Hãy đặt một mật khẩu mới khác hẳn.");
        }
        // Chỉ ghi cột password (không save cả entity) → không ghi đè thay đổi đồng thời của instance khác,
        // và không bị một save() cũ ở nơi khác hoàn tác. Đổi hash ⇒ mọi token cũ của tài khoản mất hiệu lực.
        userRepository.updatePassword(admin.getId(), passwordEncoder.encode(initialPassword));
        log.warn("Đã xoay mật khẩu tài khoản ADMIN {} theo ADMIN_INITIAL_PASSWORD. "
                + "Hãy gỡ ADMIN_RESET_PASSWORD khỏi cấu hình.", adminEmail);
    }

    /** ADMIN_EMAIL rỗng/khoảng trắng/sai dạng → tài khoản tạo ra không đăng nhập được (LoginRequest @NotBlank @Email). */
    private void assertUsableAdminEmail() {
        String email = adminEmail == null ? "" : adminEmail;
        if (!email.matches("[^@\\s]+@[^@\\s]+\\.[^@\\s]+")) {
            throw new IllegalStateException("ADMIN_EMAIL không hợp lệ: '" + adminEmail
                    + "'. Đặt một địa chỉ email đầy đủ, không khoảng trắng (vd. admin@example.com).");
        }
    }

    private static void assertWithinBcryptLimit(String password) {
        if (password.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > BCRYPT_MAX_BYTES) {
            throw new IllegalStateException("ADMIN_INITIAL_PASSWORD dài quá " + BCRYPT_MAX_BYTES
                    + " byte (UTF-8): BCrypt sẽ bỏ qua phần dư. Hãy dùng mật khẩu ngắn hơn.");
        }
    }

    private void failEmailOwnedByNonAdmin(User owner) {
        throw new IllegalStateException("Email quản trị " + adminEmail + " đã thuộc một tài khoản "
                + owner.getRole() + ". Hãy đặt ADMIN_EMAIL khác hoặc xử lý tài khoản này trước khi khởi động.");
    }

    private void bootstrapAdmin() {
        // Mật khẩu demo dự phòng CHỈ dùng khi không bắt buộc bootstrap tường minh (dev). Ở prod
        // (require-bootstrap=true) giá trị này bị bỏ qua dù có lọt vào secrets.properties dùng chung.
        String password = StringUtils.hasText(initialPassword) ? initialPassword
                : (requireExplicitBootstrap() ? null : defaultBootstrapPassword);
        if (!StringUtils.hasText(password)) {
            if (requireExplicitBootstrap()) {
                throw new IllegalStateException("CSDL chưa có tài khoản ADMIN. Đặt ADMIN_INITIAL_PASSWORD "
                        + "(và tùy chọn ADMIN_EMAIL) cho lần khởi động đầu tiên.");
            }
            log.warn("Chưa có tài khoản ADMIN và không cấu hình ADMIN_INITIAL_PASSWORD → bỏ qua việc tạo admin.");
            return;
        }
        // Kiểm tra email + mật khẩu hiệu lực TRƯỚC khi ghi DB: lỗi cấu hình không được để lại một tài khoản
        // không dùng được (bootstrap sẽ không chạy lại vì existsByRole(ADMIN) đã đúng).
        assertUsableAdminEmail();
        if (forbidDefault() && LEGACY_DEFAULT_PASSWORD.equals(password)) {
            throw new IllegalStateException("Không được tạo ADMIN với mật khẩu demo mặc định ở môi trường này.");
        }
        assertWithinBcryptLimit(password);
        User admin = User.builder()
                .name("Quản trị viên Hệ thống")
                .email(adminEmail)
                .password(passwordEncoder.encode(password))
                .role(Role.ADMIN)
                .isActive(true)
                .build();
        userRepository.save(admin);
        log.info("Đã tạo tài khoản ADMIN {}. Hãy đổi mật khẩu sau khi đăng nhập.", adminEmail);
    }

    /**
     * Kiểm tra cả admin đang bị khóa: nếu bỏ qua, admin khác có thể mở khóa (AdminService.toggleUserLock)
     * sau khi app đã khởi động và tài khoản đăng nhập được ngay bằng mật khẩu demo công khai.
     * Xoay mật khẩu (ADMIN_RESET_PASSWORD) áp dụng được cho cả tài khoản đang khóa.
     */
    private void assertNoAdminUsesDemoPassword() {
        for (User admin : userRepository.findByRole(Role.ADMIN)) {
            if (passwordEncoder.matches(LEGACY_DEFAULT_PASSWORD, admin.getPassword())) {
                throw new IllegalStateException("Tài khoản ADMIN " + admin.getEmail() + " vẫn dùng mật khẩu demo mặc định. "
                        + "Khởi động một lần với ADMIN_EMAIL=" + admin.getEmail()
                        + ", ADMIN_INITIAL_PASSWORD=<mật khẩu mới> và ADMIN_RESET_PASSWORD=true để xoay mật khẩu.");
            }
        }
    }
}
