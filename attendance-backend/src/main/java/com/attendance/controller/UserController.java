package com.attendance.controller;

import static com.attendance.dto.Dtos.*;

import com.attendance.model.UserStatus;
import com.attendance.security.AuthUser;
import com.attendance.service.UserService;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/users")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class UserController {
    private final UserService users;

    @GetMapping
    public List<UserDto> list(@RequestParam(required = false) UserStatus status) {
        return users.list(status);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public UserDto create(@Valid @RequestBody CreateUserRequest req) {
        return users.create(req);
    }

    /** Approve a pending Teacher (status ACTIVE) or disable an account (DISABLED). */
    @PatchMapping("/{id}/status")
    public UserDto setStatus(@AuthenticationPrincipal AuthUser actor, @PathVariable Long id, @Valid @RequestBody SetStatusRequest req) {
        return users.setStatus(actor, id, req.status());
    }

    @PostMapping("/{id}/reset-password")
    public MessageResponse resetPassword(@PathVariable Long id, @Valid @RequestBody ResetPasswordRequest req) {
        users.resetPassword(id, req);
        return new MessageResponse("Password reset.");
    }
}
