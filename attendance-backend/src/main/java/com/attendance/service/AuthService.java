package com.attendance.service;

import static com.attendance.dto.Dtos.*;

import com.attendance.exception.ApiException;
import com.attendance.model.Role;
import com.attendance.model.User;
import com.attendance.model.UserStatus;
import com.attendance.repository.UserRepository;
import com.attendance.security.AuthUser;
import com.attendance.security.JwtService;
import com.attendance.security.LoginRateLimiter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class AuthService {
    /** Used to spend the same time on unknown emails as on wrong passwords. */
    private volatile String dummyHash;
    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final JwtService jwt;
    private final LoginRateLimiter limiter;

    public AuthResponse login(LoginRequest req, String ip) {
        String key = LoginRateLimiter.key(req.email(), ip);
        if (limiter.isBlocked(key))
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "Too many failed attempts. Try again in 15 minutes.", "RATE_LIMITED");

        User user = users.findByEmailIgnoreCase(req.email().trim()).orElse(null);
        boolean ok = encoder.matches(req.password(), user == null ? dummyHash() : user.getPasswordHash());
        if (user == null || !ok) {
            limiter.recordFailure(key);
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Invalid email or password.", null);
        }
        if (user.getStatus() == UserStatus.PENDING)
            throw new ApiException(HttpStatus.FORBIDDEN, "Your account is waiting for Admin approval.", "PENDING_APPROVAL");
        if (user.getStatus() == UserStatus.DISABLED)
            throw new ApiException(HttpStatus.FORBIDDEN, "This account has been disabled.", "DISABLED");

        limiter.reset(key);
        return new AuthResponse(jwt.generate(user), user.getId(), user.getName(), user.getEmail(), user.getRole());
    }

    private String dummyHash() {
        if (dummyHash == null) dummyHash = encoder.encode("not-a-real-password");
        return dummyHash;
    }

    /** FR-AUTH-04: always a TEACHER, always PENDING until an Admin approves. */
    @Transactional
    public MessageResponse register(RegisterRequest req) {
        String email = req.email().trim().toLowerCase();
        if (users.existsByEmailIgnoreCase(email))
            throw ApiException.conflict("An account with this email already exists.", "EMAIL_TAKEN");
        User u = new User();
        u.setName(req.name().trim());
        u.setEmail(email);
        u.setPasswordHash(encoder.encode(req.password()));
        u.setRole(Role.TEACHER);
        u.setStatus(UserStatus.PENDING);
        users.save(u);
        return new MessageResponse("Registration received. An Admin must approve your account before you can log in.");
    }

    @Transactional(readOnly = true)
    public UserDto me(AuthUser principal) {
        return UserDto.of(users.findById(principal.id()).orElseThrow(() -> ApiException.notFound("User not found.")));
    }

    /** FR-AUTH-07 */
    @Transactional
    public void changePassword(AuthUser principal, ChangePasswordRequest req) {
        User u = users.findById(principal.id()).orElseThrow(() -> ApiException.notFound("User not found."));
        if (!encoder.matches(req.currentPassword(), u.getPasswordHash()))
            throw ApiException.badRequest("Current password is incorrect.");
        u.setPasswordHash(encoder.encode(req.newPassword()));
    }
}
