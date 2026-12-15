package com.attendance.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.attendance.config.AppProperties;
import com.attendance.model.Role;
import com.attendance.model.User;
import org.junit.jupiter.api.Test;

class JwtServiceTest {
    private static AppProperties props(String secret, long ttl) {
        return new AppProperties(new AppProperties.Jwt(secret, ttl), null, null, null, null, null, null, 3, "UTC");
    }

    private static User user() {
        User u = new User();
        u.setId(42L);
        u.setEmail("t@x.com");
        u.setRole(Role.TEACHER);
        return u;
    }

    @Test
    void issuesAndParsesToken() {
        JwtService s = new JwtService(props("0123456789012345678901234567890123456789", 60_000));
        assertThat(s.parseUserId(s.generate(user()))).contains(42L);
    }

    @Test
    void rejectsTamperedExpiredAndForeignTokens() {
        JwtService s = new JwtService(props("0123456789012345678901234567890123456789", 60_000));
        String t = s.generate(user());
        assertThat(s.parseUserId(t.substring(0, t.length() - 2) + "xx")).isEmpty();
        assertThat(s.parseUserId("garbage")).isEmpty();
        JwtService other = new JwtService(props("abcdefghijabcdefghijabcdefghijabcdefghij", 60_000));
        assertThat(s.parseUserId(other.generate(user()))).isEmpty();
        JwtService expired = new JwtService(props("0123456789012345678901234567890123456789", -1000));
        assertThat(s.parseUserId(expired.generate(user()))).isEmpty();
    }

    @Test
    void refusesShortSecret() {
        assertThatThrownBy(() -> new JwtService(props("short", 1000))).isInstanceOf(IllegalStateException.class);
    }
}
