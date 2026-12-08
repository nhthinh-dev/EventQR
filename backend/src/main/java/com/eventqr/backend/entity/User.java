package com.eventqr.backend.entity;
import com.eventqr.backend.entity.enums.Role;
import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDateTime;

@Entity @Table(name = "users")
@Data @NoArgsConstructor @AllArgsConstructor @Builder
public class User {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false, length = 100) private String name;
    @Column(nullable = false, unique = true, length = 150) private String email;
    /** updatable=false: chỉ đổi qua UserRepository.updatePassword (tránh save() cũ ghi đè mật khẩu đã xoay). */
    @Column(nullable = false, updatable = false) private String password;
    @Enumerated(EnumType.STRING) @Column(nullable = false) private Role role;
    @Column(length = 20) private String phone;
    @Column private java.time.LocalDate dob;
    /** updatable=false: chỉ đổi qua UserRepository.toggleActive (tránh save() cũ hoàn tác khóa/mở khóa). */
    @Builder.Default @Column(name = "is_active", updatable = false) private Boolean isActive = true;
    /**
     * Phiên bản phiên đăng nhập: JWT mang claim "tv"; tăng giá trị này ⇒ mọi token cũ mất hiệu lực (đăng xuất,
     * khóa/mở khóa, đổi mật khẩu). updatable=false: chỉ đổi qua UserRepository.bumpTokenVersion / updatePassword.
     */
    @Builder.Default
    @Column(name = "token_version", nullable = false, columnDefinition = "int not null default 0", updatable = false)
    private Integer tokenVersion = 0;
    @Column(name = "created_at", nullable = false, updatable = false) private LocalDateTime createdAt;
    @PrePersist protected void onCreate() { if (createdAt == null) createdAt = LocalDateTime.now(); }
}
