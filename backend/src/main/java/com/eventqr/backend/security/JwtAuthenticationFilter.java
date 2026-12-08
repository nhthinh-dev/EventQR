package com.eventqr.backend.security;

import com.eventqr.backend.entity.User;
import io.jsonwebtoken.Claims;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * Xác thực Bearer JWT ở MỌI request, đối chiếu với trạng thái HIỆN TẠI trong DB:
 * tài khoản bị khóa, mật khẩu đã đổi/xoay (claim "pst") hoặc phiên đã bị thu hồi (claim "tv") → không xác thực,
 * request đi tiếp như ẩn danh và nhận 401 ở endpoint cần đăng nhập.
 */
@Component
@RequiredArgsConstructor
public class JwtAuthenticationFilter extends OncePerRequestFilter {
    private final JwtUtil jwtUtil;
    private final CustomUserDetailsService userDetailsService;

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        try {
            String jwt = parseJwt(request);
            // Xác minh chữ ký + hạn + issuer đúng MỘT lần; mọi claim đọc từ cùng kết quả
            Claims claims = jwt == null ? null : jwtUtil.parseVerifiedClaims(jwt);
            if (claims != null && SecurityContextHolder.getContext().getAuthentication() == null) {
                CustomUserDetails details = (CustomUserDetails) userDetailsService.loadUserByUsername(claims.getSubject());
                User u = details.getUser();
                if (!Boolean.FALSE.equals(u.getIsActive())
                        && jwtUtil.isPasswordStampValid(claims, u.getPassword())
                        && jwtUtil.isTokenVersionValid(claims, u.getTokenVersion())) {
                    UsernamePasswordAuthenticationToken authentication = new UsernamePasswordAuthenticationToken(
                            details, null, details.getAuthorities());
                    authentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
                    SecurityContextHolder.getContext().setAuthentication(authentication);
                }
            }
        } catch (Exception e) {
            logger.debug("Bỏ qua token không hợp lệ", e);
        }
        filterChain.doFilter(request, response);   // gọi đúng một lần, ngoài khối try
    }

    private String parseJwt(HttpServletRequest request) {
        String headerAuth = request.getHeader("Authorization");
        if (StringUtils.hasText(headerAuth) && headerAuth.startsWith("Bearer ")) {
            return headerAuth.substring(7);
        }
        return null;
    }
}
