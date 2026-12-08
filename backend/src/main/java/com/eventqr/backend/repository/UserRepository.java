package com.eventqr.backend.repository;
import com.eventqr.backend.entity.User;
import com.eventqr.backend.entity.enums.Role;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {
    Optional<User> findByEmail(String email);
    boolean existsByEmail(String email);
    boolean existsByRole(Role role);
    List<User> findByRole(Role role);
    List<User> findByRoleAndIsActiveTrue(Role role);

    /**
     * Đặt mật khẩu mới KHÔNG điều kiện (DataSeeder xoay mật khẩu admin). Cột password là updatable=false nên đây
     * là một trong các cách DUY NHẤT để đổi nó: chỉ ghi đúng cột này (một save() đang cầm bản User cũ không thể
     * ghi đè hash cũ trở lại), và CÙNG câu lệnh tăng token_version → mọi phiên cũ bị thu hồi nguyên tử.
     */
    @Transactional
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE User u SET u.password = :hash, u.tokenVersion = u.tokenVersion + 1 WHERE u.id = :id")
    int updatePassword(@Param("id") Long id, @Param("hash") String hash);

    /**
     * Đổi mật khẩu CÓ ĐIỀU KIỆN theo đúng hash vừa xác thực: mật khẩu đã bị đổi ở nơi khác giữa lúc kiểm tra và
     * lúc ghi → không khớp dòng nào (trả 0), không ghi đè mật khẩu mới bằng mật khẩu cũ.
     */
    @Transactional
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE User u SET u.password = :newHash WHERE u.id = :id AND u.password = :oldHash")
    int replacePasswordIfUnchanged(@Param("id") Long id, @Param("oldHash") String oldHash, @Param("newHash") String newHash);

    /** Thu hồi mọi JWT đã phát hành cho tài khoản (claim "tv" cũ không còn khớp). */
    @Transactional
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE User u SET u.tokenVersion = u.tokenVersion + 1 WHERE u.id = :id")
    int bumpTokenVersion(@Param("id") Long id);

    /** Khóa/mở khóa nguyên tử (cột is_active là updatable=false); NULL được coi như đang hoạt động → khóa. */
    @Transactional
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE User u SET u.isActive = CASE WHEN u.isActive = false THEN true ELSE false END WHERE u.id = :id")
    int toggleActive(@Param("id") Long id);
}
