package com.attendance.security;

import com.attendance.model.UserStatus;
import com.attendance.repository.UserRepository;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

/** Validates the Bearer token and loads the user, so a disabled account or changed role takes effect at once. */
public class JwtAuthFilter extends OncePerRequestFilter {
    private final JwtService jwt;
    private final UserRepository users;

    public JwtAuthFilter(JwtService jwt, UserRepository users) {
        this.jwt = jwt;
        this.users = users;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
            throws ServletException, IOException {
        String header = req.getHeader("Authorization");
        if (header != null && header.startsWith("Bearer ")) {
            jwt.parseUserId(header.substring(7).trim())
               .flatMap(users::findById)
               .filter(u -> u.getStatus() == UserStatus.ACTIVE)
               .ifPresent(u -> {
                   AuthUser principal = new AuthUser(u.getId(), u.getEmail(), u.getRole());
                   SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                           principal, null, List.of(new SimpleGrantedAuthority("ROLE_" + u.getRole().name()))));
               });
        }
        chain.doFilter(req, res);
    }
}
