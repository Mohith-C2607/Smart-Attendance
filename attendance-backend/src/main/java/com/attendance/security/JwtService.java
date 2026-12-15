package com.attendance.security;

import com.attendance.config.AppProperties;
import com.attendance.model.User;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.Optional;
import javax.crypto.SecretKey;
import org.springframework.stereotype.Service;

@Service
public class JwtService {
    private static final long MAX_LIFETIME_MS = 8L * 60 * 60 * 1000;   // NFR-SEC-03
    private final SecretKey key;
    private final long lifetimeMs;

    public JwtService(AppProperties props) {
        byte[] secret = props.jwt().secret() == null ? new byte[0] : props.jwt().secret().getBytes(StandardCharsets.UTF_8);
        if (secret.length < 32) throw new IllegalStateException("JWT_SECRET must be at least 32 bytes long.");
        this.key = Keys.hmacShaKeyFor(secret);
        this.lifetimeMs = Math.min(props.jwt().expirationMs(), MAX_LIFETIME_MS);
    }

    public String generate(User user) {
        Date now = new Date();
        return Jwts.builder()
                .subject(String.valueOf(user.getId()))
                .claim("role", user.getRole().name())
                .claim("email", user.getEmail())
                .issuedAt(now)
                .expiration(new Date(now.getTime() + lifetimeMs))
                .signWith(key, Jwts.SIG.HS256)
                .compact();
    }

    /** Returns the user id when the token is correctly signed and unexpired. */
    public Optional<Long> parseUserId(String token) {
        try {
            String sub = Jwts.parser().verifyWith(key).build().parseSignedClaims(token).getPayload().getSubject();
            return Optional.of(Long.valueOf(sub));
        } catch (JwtException | IllegalArgumentException e) {
            return Optional.empty();
        }
    }
}
