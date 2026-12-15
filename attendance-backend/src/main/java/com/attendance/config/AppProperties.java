package com.attendance.config;

import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app")
public record AppProperties(Jwt jwt, Ai ai, Cors cors, Admin admin, Attendance attendance, Report report,
                            String templateKey, int retentionYears, String timeZone) {
    public record Jwt(String secret, long expirationMs) {}
    public record Ai(String url, String internalKey) {}
    public record Cors(List<String> allowedOrigins) {}
    public record Admin(String email, String password) {}
    public record Attendance(int editWindowDays) {}
    public record Report(double minPercentage) {}
}
