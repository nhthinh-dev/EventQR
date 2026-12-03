package com.eventqr.backend.security;

import com.eventqr.backend.entity.User;
import com.eventqr.backend.entity.enums.Role;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** Phase 0 – token có dấu vân tay mật khẩu cũ: không xác thực, và chuỗi filter chỉ chạy đúng một lần. */
class JwtAuthenticationFilterTest {

    private final JwtUtil jwtUtil = new JwtUtil("z".repeat(48), 600_000L);

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    private static User user(String hash) {
        return User.builder().id(7L).email("u@test.vn").role(Role.USER).password(hash).isActive(true).build();
    }

    private JwtAuthenticationFilter filterReturning(User current) {
        CustomUserDetailsService uds = mock(CustomUserDetailsService.class);
        when(uds.loadUserByUsername("u@test.vn")).thenReturn(new CustomUserDetails(current));
        return new JwtAuthenticationFilter(jwtUtil, uds);
    }

    private MockHttpServletRequest requestWith(String token) {
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/users/me");
        req.addHeader("Authorization", "Bearer " + token);
        return req;
    }

    @Test
    void staleTokenIsIgnoredAndDownstreamFailurePropagatesWithoutSecondInvocation() throws Exception {
        String token = jwtUtil.generateToken(new CustomUserDetails(user("$2a$10$oldhash")));
        JwtAuthenticationFilter filter = filterReturning(user("$2a$10$newhash"));
        FilterChain chain = mock(FilterChain.class);
        doAnswer(inv -> {
            assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
            throw new IllegalStateException("downstream");
        }).when(chain).doFilter(any(), any());

        assertThatThrownBy(() -> filter.doFilter(requestWith(token), new MockHttpServletResponse(), chain))
                .hasMessage("downstream");
        verify(chain, times(1)).doFilter(any(), any());
    }

    @Test
    void currentTokenAuthenticatesOnce() throws Exception {
        User current = user("$2a$10$samehash");
        String token = jwtUtil.generateToken(new CustomUserDetails(current));
        FilterChain chain = mock(FilterChain.class);
        doAnswer(inv -> {
            assertThat(SecurityContextHolder.getContext().getAuthentication()).isNotNull();
            return null;
        }).when(chain).doFilter(any(), any());

        filterReturning(current).doFilter(requestWith(token), new MockHttpServletResponse(), chain);
        verify(chain, times(1)).doFilter(any(), any());
    }
}
