package com.eventqr.backend;

import com.eventqr.backend.component.DataSeeder;
import com.eventqr.backend.entity.User;
import com.eventqr.backend.entity.enums.Role;
import com.eventqr.backend.repository.UserRepository;
import com.eventqr.backend.security.JwtUtil;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.assertThatNoException;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** Phase 0 – cấu hình nguy hiểm phải bị chặn ngay khi khởi động. */
class StartupConfigTest {

    private static final PasswordEncoder ENCODER = new BCryptPasswordEncoder(4);

    @Test
    void jwtSecretMustBePresentAndStrong() {
        assertThatThrownBy(() -> new JwtUtil("", 86_400_000L)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> new JwtUtil("short-secret", 86_400_000L)).isInstanceOf(IllegalStateException.class);
        assertThatNoException().isThrownBy(() -> new JwtUtil("x".repeat(32), 86_400_000L));
    }

    @Test
    void jwtLifetimeBelowOneMinuteIsRejected() {
        assertThatThrownBy(() -> new JwtUtil("x".repeat(32), 0L)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> new JwtUtil("x".repeat(32), 999L)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> new JwtUtil("x".repeat(32), 59_999L)).isInstanceOf(IllegalStateException.class);
        assertThatNoException().isThrownBy(() -> new JwtUtil("x".repeat(32), 60_000L));
    }

    @Test
    void publishedJwtSecretsAreRejected() {
        for (String published : List.of(
                "event_ticket_qr_checkin_secret_key_must_be_very_long_32_chars!",
                "dan_chuoi_base64_48_byte_vao_day",
                "dGVzdC1zZWNyZXQtdGVzdC1zZWNyZXQtdGVzdC1zZWNyZXQtdGVzdC1zZWNyZXQ=")) {
            assertThatThrownBy(() -> new JwtUtil(published, 86_400_000L))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("công khai");
        }
    }

    /** Cấu hình kiểu prod: không có mật khẩu demo dự phòng. */
    private DataSeeder seeder(UserRepository repo, PasswordEncoder enc, String password,
                              boolean reset, boolean requireBootstrap, boolean forbidDefault) {
        return seeder(repo, enc, password, "", reset, requireBootstrap, forbidDefault);
    }

    private DataSeeder seeder(UserRepository repo, PasswordEncoder enc, String password, String devDefault,
                              boolean reset, boolean requireBootstrap, boolean forbidDefault) {
        DataSeeder seeder = new DataSeeder(repo, enc);
        ReflectionTestUtils.setField(seeder, "adminEmail", "admin@gmail.com");
        ReflectionTestUtils.setField(seeder, "initialPassword", password);
        ReflectionTestUtils.setField(seeder, "defaultBootstrapPassword", devDefault);
        ReflectionTestUtils.setField(seeder, "resetPassword", reset);
        ReflectionTestUtils.setField(seeder, "requireBootstrap", requireBootstrap);
        ReflectionTestUtils.setField(seeder, "forbidDefaultPassword", forbidDefault);
        return seeder;
    }

    private static User admin(long id, String email, String hash, Boolean active) {
        return User.builder().id(id).email(email).role(Role.ADMIN).password(hash).isActive(active).build();
    }

    @Test
    void devWithoutPasswordSkipsAdminCreation() {
        UserRepository repo = mock(UserRepository.class);
        when(repo.findByEmail(any())).thenReturn(Optional.empty());
        seeder(repo, mock(PasswordEncoder.class), "", false, false, false).run();
        verify(repo, never()).save(any());
    }

    @Test
    void devBootstrapsWithDefaultPasswordOnEmptyDatabase() {
        UserRepository repo = mock(UserRepository.class);
        when(repo.findByEmail(any())).thenReturn(Optional.empty());
        when(repo.existsByRole(Role.ADMIN)).thenReturn(false);
        seeder(repo, ENCODER, "", "admin123", false, false, false).run();
        verify(repo).save(argThat(u -> u.getRole() == Role.ADMIN && ENCODER.matches("admin123", u.getPassword())));
    }

    @Test
    void devResetWithoutExplicitPasswordFailsInsteadOfUsingDemoDefault() {
        UserRepository repo = mock(UserRepository.class);
        when(repo.existsByRole(Role.ADMIN)).thenReturn(true);
        User existing = admin(1L, "admin@gmail.com", ENCODER.encode("My-Own-Pass1"), true);
        when(repo.findByEmail(any())).thenReturn(Optional.of(existing));
        assertThatThrownBy(() -> seeder(repo, ENCODER, "", "admin123", true, false, false).run())
                .isInstanceOf(IllegalStateException.class);
        verify(repo, never()).save(any());
        verify(repo, never()).updatePassword(any(), any());
        assertThat(ENCODER.matches("My-Own-Pass1", existing.getPassword())).isTrue();
    }

    @Test
    void resetWithoutTargetAccountFailsStartup() {
        UserRepository repo = mock(UserRepository.class);
        when(repo.findByEmail(any())).thenReturn(Optional.empty());
        when(repo.existsByRole(Role.ADMIN)).thenReturn(true);
        assertThatThrownBy(() -> seeder(repo, ENCODER, "N3w-Strong-Pass", true, true, true).run())
                .isInstanceOf(IllegalStateException.class);
        verify(repo, never()).save(any());
        verify(repo, never()).updatePassword(any(), any());
    }

    @Test
    void prodRefusesToStartWithoutAnyAdminOrPassword() {
        UserRepository repo = mock(UserRepository.class);
        when(repo.findByEmail(any())).thenReturn(Optional.empty());
        when(repo.existsByRole(Role.ADMIN)).thenReturn(false);
        assertThatThrownBy(() -> seeder(repo, mock(PasswordEncoder.class), "", false, true, true).run())
                .isInstanceOf(IllegalStateException.class);
        verify(repo, never()).save(any());
    }

    @Test
    void prodRejectsDemoPasswordAsInitialPassword() {
        UserRepository repo = mock(UserRepository.class);
        assertThatThrownBy(() -> seeder(repo, ENCODER, "admin123", false, true, true).run())
                .isInstanceOf(IllegalStateException.class);
        verify(repo, never()).save(any());
    }

    @Test
    void prodCreatesAdminWithConfiguredPassword() {
        UserRepository repo = mock(UserRepository.class);
        when(repo.findByEmail(any())).thenReturn(Optional.empty());
        when(repo.existsByRole(Role.ADMIN)).thenReturn(false);
        seeder(repo, ENCODER, "N3w-Strong-Pass", false, true, true).run();
        verify(repo).save(argThat(u -> u.getRole() == Role.ADMIN && ENCODER.matches("N3w-Strong-Pass", u.getPassword())));
    }

    @Test
    void adminEmailOwnedByNonAdminFailsLoudly() {
        UserRepository repo = mock(UserRepository.class);
        when(repo.findByEmail(any())).thenReturn(Optional.of(
                User.builder().id(2L).email("admin@gmail.com").role(Role.USER).password("x").build()));
        assertThatThrownBy(() -> seeder(repo, ENCODER, "N3w-Strong-Pass", false, true, true).run())
                .isInstanceOf(IllegalStateException.class);
        verify(repo, never()).save(any());
    }

    @Test
    void unusedBootstrapEmailOwnedByUserDoesNotBlockWhenAdminExists() {
        UserRepository repo = mock(UserRepository.class);
        when(repo.findByEmail(any())).thenReturn(Optional.of(
                User.builder().id(2L).email("admin@gmail.com").role(Role.USER).password("x").build()));
        when(repo.existsByRole(Role.ADMIN)).thenReturn(true);
        when(repo.findByRole(Role.ADMIN)).thenReturn(List.of(
                admin(1L, "ops@example.com", ENCODER.encode("N3w-Strong-Pass"), true)));
        assertThatNoException().isThrownBy(() -> seeder(repo, ENCODER, "", false, true, true).run());
        verify(repo, never()).save(any());
    }

    @Test
    void resetTargetOwnedByNonAdminFailsLoudly() {
        UserRepository repo = mock(UserRepository.class);
        User user = User.builder().id(2L).email("admin@gmail.com").role(Role.USER).password("x").build();
        when(repo.findByEmail(any())).thenReturn(Optional.of(user));
        when(repo.existsByRole(Role.ADMIN)).thenReturn(true);
        assertThatThrownBy(() -> seeder(repo, ENCODER, "N3w-Strong-Pass", true, true, true).run())
                .isInstanceOf(IllegalStateException.class);
        verify(repo, never()).save(any());
        verify(repo, never()).updatePassword(any(), any());
        assertThat(user.getPassword()).isEqualTo("x");
    }

    @Test
    void resetToSamePasswordIsRejected() {
        UserRepository repo = mock(UserRepository.class);
        when(repo.existsByRole(Role.ADMIN)).thenReturn(true);
        User existing = admin(1L, "admin@gmail.com", ENCODER.encode("Curr3nt-Pass"), true);
        when(repo.findByEmail(any())).thenReturn(Optional.of(existing));
        assertThatThrownBy(() -> seeder(repo, ENCODER, "Curr3nt-Pass", true, true, true).run())
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("trùng");
        verify(repo, never()).updatePassword(any(), any());
    }

    @Test
    void resetDifferingOnlyBeyondBcryptLimitIsRejected() {
        UserRepository repo = mock(UserRepository.class);
        when(repo.existsByRole(Role.ADMIN)).thenReturn(true);
        String prefix = "A1-" + "x".repeat(69);                       // đúng 72 byte
        User existing = admin(1L, "admin@gmail.com", ENCODER.encode(prefix), true);
        when(repo.findByEmail(any())).thenReturn(Optional.of(existing));
        assertThatThrownBy(() -> seeder(repo, ENCODER, prefix + "khac-o-cuoi", true, true, true).run())
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("72");
        verify(repo, never()).updatePassword(any(), any());
    }

    @Test
    void prodIgnoresInheritedDemoBootstrapPassword() {
        // secrets.properties dùng chung lỡ chứa app.admin.default-bootstrap-password → prod vẫn đòi ADMIN_INITIAL_PASSWORD
        UserRepository repo = mock(UserRepository.class);
        when(repo.findByEmail(any())).thenReturn(Optional.empty());
        when(repo.existsByRole(Role.ADMIN)).thenReturn(false);
        assertThatThrownBy(() -> seeder(repo, ENCODER, "", "admin123", false, true, true).run())
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("ADMIN_INITIAL_PASSWORD");
        assertThatThrownBy(() -> seeder(repo, ENCODER, "", "Some-Other-Pass1", false, true, true).run())
                .isInstanceOf(IllegalStateException.class);
        verify(repo, never()).save(any());
    }

    @Test
    void demoBootstrapPasswordIsRejectedBeforeInsertWhenForbidden() {
        UserRepository repo = mock(UserRepository.class);
        when(repo.findByEmail(any())).thenReturn(Optional.empty());
        when(repo.existsByRole(Role.ADMIN)).thenReturn(false);
        assertThatThrownBy(() -> seeder(repo, ENCODER, "", "admin123", false, false, true).run())
                .isInstanceOf(IllegalStateException.class);
        verify(repo, never()).save(any());
    }

    @Test
    void blankOrInvalidAdminEmailIsRejectedBeforeInsert() {
        for (String bad : new String[]{"", "   ", " admin@gmail.com", "khong-phai-email"}) {
            UserRepository repo = mock(UserRepository.class);
            when(repo.findByEmail(any())).thenReturn(Optional.empty());
            when(repo.existsByRole(Role.ADMIN)).thenReturn(false);
            DataSeeder seeder = seeder(repo, ENCODER, "N3w-Strong-Pass", false, true, true);
            ReflectionTestUtils.setField(seeder, "adminEmail", bad);
            assertThatThrownBy(seeder::run).isInstanceOf(IllegalStateException.class).hasMessageContaining("ADMIN_EMAIL");
            verify(repo, never()).save(any());
        }
    }

    @Test
    void resetWorksForExistingAdminWithUnusualButValidLoginName() {
        UserRepository repo = mock(UserRepository.class);
        when(repo.existsByRole(Role.ADMIN)).thenReturn(true);
        User ops = admin(5L, "ops@localhost", ENCODER.encode("admin123"), true);
        when(repo.findByEmail("ops@localhost")).thenReturn(Optional.of(ops));
        when(repo.findByRole(Role.ADMIN)).thenReturn(List.of(ops));
        when(repo.updatePassword(eq(5L), any())).thenAnswer(inv -> {
            ops.setPassword(inv.getArgument(1));
            return 1;
        });
        DataSeeder seeder = seeder(repo, ENCODER, "N3w-Strong-Pass", true, true, true);
        ReflectionTestUtils.setField(seeder, "adminEmail", "ops@localhost");
        assertThatNoException().isThrownBy(seeder::run);
        verify(repo).updatePassword(eq(5L), argThat(h -> ENCODER.matches("N3w-Strong-Pass", h)));
    }

    @Test
    void prodProfileEnforcesChecksEvenWhenFlagsAreRelaxed() {
        // prod + secrets dùng chung lỡ đặt forbid-default-password=false / require-bootstrap=false
        UserRepository repo = mock(UserRepository.class);
        User legacy = admin(1L, "admin@gmail.com", ENCODER.encode("admin123"), true);
        when(repo.findByEmail(any())).thenReturn(Optional.of(legacy));
        when(repo.existsByRole(Role.ADMIN)).thenReturn(true);
        when(repo.findByRole(Role.ADMIN)).thenReturn(List.of(legacy));
        DataSeeder relaxedProd = seeder(repo, ENCODER, "", "admin123", false, false, false);
        ReflectionTestUtils.setField(relaxedProd, "prodProfileActive", true);
        assertThatThrownBy(relaxedProd::run).isInstanceOf(IllegalStateException.class);

        UserRepository empty = mock(UserRepository.class);
        when(empty.findByEmail(any())).thenReturn(Optional.empty());
        when(empty.existsByRole(Role.ADMIN)).thenReturn(false);
        DataSeeder relaxedProdEmpty = seeder(empty, ENCODER, "", "admin123", false, false, false);
        ReflectionTestUtils.setField(relaxedProdEmpty, "prodProfileActive", true);
        assertThatThrownBy(relaxedProdEmpty::run).isInstanceOf(IllegalStateException.class);
        verify(empty, never()).save(any());
    }

    @Test
    void bootstrapPasswordOverBcryptLimitIsRejected() {
        UserRepository repo = mock(UserRepository.class);
        when(repo.findByEmail(any())).thenReturn(Optional.empty());
        when(repo.existsByRole(Role.ADMIN)).thenReturn(false);
        assertThatThrownBy(() -> seeder(repo, ENCODER, "A1-" + "y".repeat(70), false, true, true).run())
                .isInstanceOf(IllegalStateException.class);
        verify(repo, never()).save(any());
    }

    @Test
    void legacyDefaultAdminPasswordBlocksProdUntilRotated() {
        UserRepository repo = mock(UserRepository.class);
        when(repo.existsByRole(Role.ADMIN)).thenReturn(true);
        User legacy = admin(1L, "admin@gmail.com", ENCODER.encode("admin123"), true);
        when(repo.findByEmail(any())).thenReturn(Optional.of(legacy));
        when(repo.findByRole(Role.ADMIN)).thenReturn(List.of(legacy));

        assertThatThrownBy(() -> seeder(repo, ENCODER, "", false, true, true).run())
                .isInstanceOf(IllegalStateException.class);

        // Giả lập UPDATE cột password trong DB: lần đọc sau (findByRole) thấy hash mới
        when(repo.updatePassword(eq(1L), any())).thenAnswer(inv -> {
            legacy.setPassword(inv.getArgument(1));
            return 1;
        });
        seeder(repo, ENCODER, "N3w-Strong-Pass", true, true, true).run();
        // Xoay chỉ ghi đúng cột password, không save() cả entity
        verify(repo).updatePassword(eq(1L), argThat(h -> ENCODER.matches("N3w-Strong-Pass", h)));
        verify(repo, never()).save(any());
        assertThat(ENCODER.matches("admin123", legacy.getPassword())).isFalse();
    }

    @Test
    void anotherActiveAdminOnDemoPasswordBlocksProd() {
        UserRepository repo = mock(UserRepository.class);
        when(repo.existsByRole(Role.ADMIN)).thenReturn(true);
        User configured = admin(1L, "ops@example.com", ENCODER.encode("N3w-Strong-Pass"), true);
        User other = admin(2L, "admin@gmail.com", ENCODER.encode("admin123"), null);
        when(repo.findByEmail(any())).thenReturn(Optional.of(configured));
        when(repo.findByRole(Role.ADMIN)).thenReturn(List.of(configured, other));
        assertThatThrownBy(() -> seeder(repo, ENCODER, "", false, true, true).run())
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("admin@gmail.com");
    }

    @Test
    void lockedAdminOnDemoPasswordAlsoBlocksProd() {
        UserRepository repo = mock(UserRepository.class);
        when(repo.existsByRole(Role.ADMIN)).thenReturn(true);
        User configured = admin(1L, "admin@gmail.com", ENCODER.encode("N3w-Strong-Pass"), true);
        User disabled = admin(2L, "old@example.com", ENCODER.encode("admin123"), false);
        when(repo.findByEmail(any())).thenReturn(Optional.of(configured));
        when(repo.findByRole(Role.ADMIN)).thenReturn(List.of(configured, disabled));
        assertThatThrownBy(() -> seeder(repo, ENCODER, "", false, true, true).run())
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("old@example.com");
    }
}
