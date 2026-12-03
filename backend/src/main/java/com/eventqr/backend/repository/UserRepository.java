package com.eventqr.backend.repository;
import com.eventqr.backend.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {
    Optional<User> findByEmail(String email);
    boolean existsByEmail(String email);
    boolean existsByRole(com.eventqr.backend.entity.enums.Role role);
    java.util.List<User> findByRole(com.eventqr.backend.entity.enums.Role role);
}
