package com.attendance.service;

import static com.attendance.dto.Dtos.*;

import com.attendance.exception.ApiException;
import com.attendance.model.User;
import com.attendance.model.UserStatus;
import com.attendance.repository.UserRepository;
import com.attendance.security.AuthUser;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Admin-only account management (FR-AUTH-04, FR-AUTH-07, FR-CLS-02 support). */
@Service
@RequiredArgsConstructor
@Transactional
public class UserService {
    private final UserRepository users;
    private final PasswordEncoder encoder;

    @Transactional(readOnly = true)
    public List<UserDto> list(UserStatus status) {
        List<User> found = status == null ? users.findAllByOrderByNameAsc() : users.findByStatusOrderByCreatedAtAsc(status);
        return found.stream().map(UserDto::of).toList();
    }

    public UserDto create(CreateUserRequest req) {
        String email = req.email().trim().toLowerCase();
        if (users.existsByEmailIgnoreCase(email)) throw ApiException.conflict("Email already in use.", "EMAIL_TAKEN");
        User u = new User();
        u.setName(req.name().trim());
        u.setEmail(email);
        u.setPasswordHash(encoder.encode(req.password()));
        u.setRole(req.role());
        u.setStatus(UserStatus.ACTIVE);
        return UserDto.of(users.save(u));
    }

    public UserDto setStatus(AuthUser actor, Long id, UserStatus status) {
        if (actor.id().equals(id) && status != UserStatus.ACTIVE)
            throw ApiException.badRequest("You cannot disable your own account.");
        User u = users.findById(id).orElseThrow(() -> ApiException.notFound("User not found."));
        u.setStatus(status);
        return UserDto.of(u);
    }

    public void resetPassword(Long id, ResetPasswordRequest req) {
        User u = users.findById(id).orElseThrow(() -> ApiException.notFound("User not found."));
        u.setPasswordHash(encoder.encode(req.newPassword()));
    }
}
