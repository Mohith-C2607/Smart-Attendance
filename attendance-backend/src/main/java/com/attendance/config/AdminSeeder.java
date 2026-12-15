package com.attendance.config;

import com.attendance.model.Role;
import com.attendance.model.User;
import com.attendance.model.UserStatus;
import com.attendance.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/** FR-AUTH-04: the first Admin comes from configuration, never from public registration. */
@Component
public class AdminSeeder implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(AdminSeeder.class);
    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final AppProperties props;

    public AdminSeeder(UserRepository users, PasswordEncoder encoder, AppProperties props) {
        this.users = users;
        this.encoder = encoder;
        this.props = props;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (users.existsByRole(Role.ADMIN)) return;
        String email = props.admin().email();
        String password = props.admin().password();
        if (email == null || email.isBlank() || password == null || password.length() < 10) {
            log.warn("No ADMIN account exists. Set ADMIN_EMAIL and ADMIN_PASSWORD (10+ characters) and restart.");
            return;
        }
        User admin = new User();
        admin.setName("Administrator");
        admin.setEmail(email.trim().toLowerCase());
        admin.setPasswordHash(encoder.encode(password));
        admin.setRole(Role.ADMIN);
        admin.setStatus(UserStatus.ACTIVE);
        users.save(admin);
        log.info("Seeded initial ADMIN account {}", admin.getEmail());
    }
}
