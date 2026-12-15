package com.attendance.security;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class LoginRateLimiterTest {
    @Test
    void blocksAfterFiveFailuresAndResetsOnSuccess() {
        LoginRateLimiter l = new LoginRateLimiter();
        String k = LoginRateLimiter.key("A@x.com", "1.2.3.4");
        for (int i = 0; i < 4; i++) l.recordFailure(k);
        assertThat(l.isBlocked(k)).isFalse();
        l.recordFailure(k);
        assertThat(l.isBlocked(k)).isTrue();
        assertThat(l.isBlocked(LoginRateLimiter.key("other@x.com", "1.2.3.4"))).isFalse();
        l.reset(k);
        assertThat(l.isBlocked(k)).isFalse();
    }

    @Test
    void keyIsCaseInsensitiveOnEmail() {
        assertThat(LoginRateLimiter.key("A@X.com", "ip")).isEqualTo(LoginRateLimiter.key("a@x.com", "ip"));
    }
}
