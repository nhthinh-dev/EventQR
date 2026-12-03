package com.eventqr.backend.repository;
import com.eventqr.backend.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;
import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {
    Optional<User> findByEmail(String email);
    boolean existsByEmail(String email);
    boolean existsByRole(com.eventqr.backend.entity.enums.Role role);
    java.util.List<User> findByRole(com.eventqr.backend.entity.enums.Role role);

    /**
     * Cách DUY NHẤT để đổi mật khẩu (cột password là updatable=false): chỉ ghi đúng cột này, nên một lần
     * save() khác đang cầm bản User cũ không thể ghi đè hash cũ trở lại. Trả về số dòng cập nhật.
     */
    @Transactional
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE User u SET u.password = :hash WHERE u.id = :id")
    int updatePassword(@Param("id") Long id, @Param("hash") String hash);

    /** Khóa/mở khóa nguyên tử (cột is_active là updatable=false); NULL được coi như đang hoạt động → khóa. */
    @Transactional
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE User u SET u.isActive = CASE WHEN u.isActive = false THEN true ELSE false END WHERE u.id = :id")
    int toggleActive(@Param("id") Long id);
}
