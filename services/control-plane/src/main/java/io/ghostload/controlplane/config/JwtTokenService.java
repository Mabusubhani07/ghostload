package io.ghostload.controlplane.config;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;

@Service
public class JwtTokenService {

    private final SecretKey secretKey;
    private final String issuer;
    private final long ttlSeconds;

    public JwtTokenService(GhostloadProperties properties) {
        String rawSecret = properties.jwt().secret();
        byte[] bytes = rawSecret.getBytes(StandardCharsets.UTF_8);
        if (bytes.length < 32) {
            throw new IllegalStateException("GHOSTLOAD JWT secret must be at least 32 bytes.");
        }
        this.secretKey = Keys.hmacShaKeyFor(bytes);
        this.issuer = properties.jwt().issuer();
        this.ttlSeconds = properties.jwt().ttlSeconds();
    }

    public String issueToken(AuthenticatedUser user) {
        Instant now = Instant.now();
        return Jwts.builder()
                .issuer(issuer)
                .subject(user.userId())
                .claim("email", user.email())
                .claim("fullName", user.fullName())
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plusSeconds(ttlSeconds)))
                .signWith(secretKey)
                .compact();
    }

    public AuthenticatedUser parseToken(String token) {
        Claims claims = Jwts.parser()
                .verifyWith(secretKey)
                .requireIssuer(issuer)
                .build()
                .parseSignedClaims(token)
                .getPayload();
        return new AuthenticatedUser(
                claims.getSubject(),
                claims.get("email", String.class),
                claims.get("fullName", String.class)
        );
    }

    public long getTtlSeconds() {
        return ttlSeconds;
    }
}
