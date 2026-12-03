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

    private DataSeeder seeder(UserRepository repo, PasswordEncoder enc, String password,
                              boolean reset, boolean requireBootstrap, boolean forbidDefault) {
        DataSeeder seeder = new DataSeeder(repo, enc);
        ReflectionTestUtils.setField(seeder, "adminEmail", "admin@gmail.com");
        ReflectionTestUtils.setField(seeder, "initialPassword", password);
        ReflectionTestUtils.setField(seeder, "resetPassword", reset);
        ReflectionTestUtils.setField(seeder, "requireBootstrap", requireBootstrap);
        ReflectionTestUtils.setField(seeder, "forbidDefaultPassword", forbidDefault);
        return seeder;
    }

    private static User admin(String hash) {
        return User.builder().id(1L).email("admin@gmail.com").role(Role.ADMIN).password(hash).build();
    }

    @Test
    void devWithoutPasswordSkipsAdminCreation() throws Exception {
        UserRepository repo = mock(UserRepository.class);
        when(repo.findByEmail(any())).thenReturn(Optional.empty());
        seeder(repo, mock(PasswordEncoder.class), "", false, false, false).run();
        verify(repo, never()).save(any());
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
    void prodCreatesAdminWithConfiguredPassword() throws Exception {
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
    void legacyDefaultAdminPasswordBlocksProdUntilRotated() throws Exception {
        UserRepository repo = mock(UserRepository.class);
        User legacy = admin(ENCODER.encode("admin123"));
        when(repo.findByEmail(any())).thenReturn(Optional.of(legacy));

        assertThatThrownBy(() -> seeder(repo, ENCODER, "", false, true, true).run())
                .isInstanceOf(IllegalStateException.class);

        seeder(repo, ENCODER, "N3w-Strong-Pass", true, true, true).run();
        verify(repo).save(legacy);
        assertThat(ENCODER.matches("N3w-Strong-Pass", legacy.getPassword())).isTrue();
        assertThat(ENCODER.matches("admin123", legacy.getPassword())).isFalse();
    }
}
