package com.eventqr.backend.security;

import com.eventqr.backend.entity.User;
import com.eventqr.backend.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsPasswordService;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Nạp tài khoản cho Spring Security và TỰ NÂNG CẤP hash BCrypt cũ (cost 10 → 12) khi đăng nhập đúng:
 * DaoAuthenticationProvider gọi {@link #updatePassword} khi PasswordEncoder báo hash cần nâng cấp.
 */
@Service
@RequiredArgsConstructor
public class CustomUserDetailsService implements UserDetailsService, UserDetailsPasswordService {
    private final UserRepository userRepository;

    @Override
    public UserDetails loadUserByUsername(String email) throws UsernameNotFoundException {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new UsernameNotFoundException("User not found"));
        return new CustomUserDetails(user);
    }

    /**
     * users.password là updatable=false: chỉ UPDATE đúng một cột và CÓ ĐIỀU KIỆN theo hash vừa xác thực. Nếu mật
     * khẩu vừa được đổi/xoay sau bước kiểm tra nhưng trước bước nâng cấp, UPDATE không khớp dòng nào → không ghi
     * đè mật khẩu mới bằng mật khẩu cũ, và hủy lần đăng nhập này (AuthService trả 401 + LOGIN_FAILED).
     */
    @Override
    @Transactional
    public UserDetails updatePassword(UserDetails details, String newEncodedPassword) {
        User u = ((CustomUserDetails) details).getUser();
        if (userRepository.replacePasswordIfUnchanged(u.getId(), details.getPassword(), newEncodedPassword) == 0) {
            throw new BadCredentialsException("Mật khẩu vừa thay đổi");
        }
        // DaoAuthenticationProvider vẫn trả về PRINCIPAL CŨ (không phải UserDetails trả về dưới đây): cập nhật luôn
        // đối tượng đó, nếu không JWT phát hành ngay sau sẽ mang dấu vân tay của hash cũ và bị từ chối ngay.
        u.setPassword(newEncodedPassword);
        // Trả về đúng trạng thái đã lưu để token phát hành sau đó mang dấu vân tay của hash mới
        return new CustomUserDetails(userRepository.findById(u.getId())
                .orElseThrow(() -> new BadCredentialsException("Tài khoản không còn tồn tại")));
    }
}
