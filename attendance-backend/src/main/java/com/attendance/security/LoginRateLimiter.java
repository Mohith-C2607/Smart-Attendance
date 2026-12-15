package com.attendance.security;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;
import org.springframework.stereotype.Component;

/** NFR-SEC-07: 5 failed logins per 15 minutes per account and IP (in memory, single instance). */
@Component
public class LoginRateLimiter {
    static final int MAX_FAILURES = 5;
    static final long WINDOW_MS = 15 * 60 * 1000L;
    private final Map<String, Deque<Long>> failures = new HashMap<>();

    public static String key(String email, String ip) {
        return (email == null ? "" : email.trim().toLowerCase()) + "|" + ip;
    }

    public synchronized boolean isBlocked(String key) {
        Deque<Long> q = failures.get(key);
        if (q == null) return false;
        prune(q, System.currentTimeMillis());
        if (q.isEmpty()) failures.remove(key);
        return q.size() >= MAX_FAILURES;
    }

    public synchronized void recordFailure(String key) {
        long now = System.currentTimeMillis();
        if (failures.size() > 10_000) failures.values().removeIf(q -> { prune(q, now); return q.isEmpty(); });
        Deque<Long> q = failures.computeIfAbsent(key, k -> new ArrayDeque<>());
        prune(q, now);
        q.addLast(now);
    }

    public synchronized void reset(String key) {
        failures.remove(key);
    }

    private static void prune(Deque<Long> q, long now) {
        while (!q.isEmpty() && now - q.peekFirst() > WINDOW_MS) q.removeFirst();
    }
}
