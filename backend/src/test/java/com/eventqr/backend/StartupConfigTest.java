package com.eventqr.backend;

import com.eventqr.backend.component.DataSeeder;
import com.eventqr.backend.repository.UserRepository;
import com.eventqr.backend.security.JwtUtil;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.assertThatNoException;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** Phase 0 – cấu hình nguy hiểm phải bị chặn ngay khi khởi động. */
class StartupConfigTest {

    @Test
    void jwtSecretMustBePresentAndStrong() {
        assertThatThrownBy(() -> new JwtUtil("", 86_400_000L)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> new JwtUtil("short-secret", 86_400_000L)).isInstanceOf(IllegalStateException.class);
        assertThatNoException().isThrownBy(() -> new JwtUtil("x".repeat(32), 86_400_000L));
    }

    @Test
    void noAdminIsCreatedWithoutConfiguredPassword() throws Exception {
        UserRepository repo = mock(UserRepository.class);
        when(repo.existsByEmail(any())).thenReturn(false);
        DataSeeder seeder = new DataSeeder(repo, mock(PasswordEncoder.class));
        ReflectionTestUtils.setField(seeder, "adminEmail", "admin@gmail.com");
        ReflectionTestUtils.setField(seeder, "initialPassword", "");

        seeder.run();

        verify(repo, never()).save(any());
    }
}
