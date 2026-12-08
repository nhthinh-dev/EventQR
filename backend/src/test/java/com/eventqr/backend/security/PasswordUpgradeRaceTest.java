package com.eventqr.backend.security;

import com.eventqr.backend.entity.User;
import com.eventqr.backend.entity.enums.Role;
import com.eventqr.backend.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.BadCredentialsException;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

/**
 * Phase 3.1 – nâng cấp hash khi đăng nhập là UPDATE CÓ ĐIỀU KIỆN: nếu mật khẩu vừa bị đổi giữa lúc kiểm tra và
 * lúc nâng cấp, không ghi đè mật khẩu mới và hủy lần đăng nhập.
 */
class PasswordUpgradeRaceTest {

    private static User user(String hash) {
        return User.builder().id(5L).email("u@x.vn").role(Role.USER).password(hash).build();
    }

    @Test
    void upgradeAbortsWhenHashChangedConcurrently() {
        UserRepository repo = mock(UserRepository.class);
        when(repo.replacePasswordIfUnchanged(5L, "$2a$10$old", "$2a$12$new")).thenReturn(0);
        CustomUserDetailsService svc = new CustomUserDetailsService(repo);

        assertThatThrownBy(() -> svc.updatePassword(new CustomUserDetails(user("$2a$10$old")), "$2a$12$new"))
                .isInstanceOf(BadCredentialsException.class);
        verify(repo, never()).updatePassword(anyLong(), anyString());
    }

    @Test
    void upgradeReturnsFreshlyStoredUser() {
        UserRepository repo = mock(UserRepository.class);
        when(repo.replacePasswordIfUnchanged(5L, "$2a$10$old", "$2a$12$new")).thenReturn(1);
        when(repo.findById(5L)).thenReturn(Optional.of(user("$2a$12$new")));
        CustomUserDetailsService svc = new CustomUserDetailsService(repo);

        assertThat(svc.updatePassword(new CustomUserDetails(user("$2a$10$old")), "$2a$12$new").getPassword())
                .isEqualTo("$2a$12$new");
    }
}
