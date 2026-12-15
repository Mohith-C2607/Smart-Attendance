package com.attendance.security;

import com.attendance.model.Role;

public record AuthUser(Long id, String email, Role role) {
    public boolean isAdmin() { return role == Role.ADMIN; }
}
