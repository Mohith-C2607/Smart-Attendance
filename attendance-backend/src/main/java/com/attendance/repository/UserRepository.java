package com.attendance.repository;

import com.attendance.model.Role;
import com.attendance.model.User;
import com.attendance.model.UserStatus;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UserRepository extends JpaRepository<User, Long> {
    Optional<User> findByEmailIgnoreCase(String email);
    boolean existsByEmailIgnoreCase(String email);
    boolean existsByRole(Role role);
    List<User> findByStatusOrderByCreatedAtAsc(UserStatus status);
    List<User> findAllByOrderByNameAsc();
}
