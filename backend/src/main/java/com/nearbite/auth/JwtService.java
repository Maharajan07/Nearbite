package com.nearbite.auth;

import com.nearbite.user.User;
import com.nearbite.user.UserRole;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;
import javax.crypto.SecretKey;
import org.springframework.stereotype.Service;

@Service
public class JwtService {

    private final SecretKey signingKey;
    private final long accessTokenTtlSeconds;

    public JwtService(AuthProperties props) {
        String secret = props.jwtSecret();
        if (secret == null || secret.getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalStateException("nearbite.auth.jwt-secret must be at least 32 bytes");
        }
        this.signingKey = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        this.accessTokenTtlSeconds = props.accessTokenTtlSeconds();
    }

    public String generateAccessToken(User user) {
        Instant now = Instant.now();
        Instant expiresAt = now.plusSeconds(accessTokenTtlSeconds);
        return Jwts.builder()
                .subject(user.getId().toString())
                .claim("phone", user.getPhone())
                .claim("role", user.getRole().name())
                .claim("name", user.getName())
                .claim("lang", user.getLanguage())
                .issuedAt(Date.from(now))
                .expiration(Date.from(expiresAt))
                .signWith(signingKey)
                .compact();
    }

    public record ParsedToken(AuthenticatedUser user, Instant expiresAt) {
    }

    public ParsedToken parseWithExpiry(String token) {
        Claims claims = Jwts.parser()
                .verifyWith(signingKey)
                .build()
                .parseSignedClaims(token)
                .getPayload();

        AuthenticatedUser user = new AuthenticatedUser(
                UUID.fromString(claims.getSubject()),
                claims.get("phone", String.class),
                UserRole.valueOf(claims.get("role", String.class)),
                claims.get("name", String.class),
                claims.get("lang", String.class));
        Instant exp = claims.getExpiration() != null
                ? claims.getExpiration().toInstant()
                : Instant.now().plusSeconds(accessTokenTtlSeconds);
        return new ParsedToken(user, exp);
    }

    public AuthenticatedUser parseAndVerify(String token) {
        return parseWithExpiry(token).user();
    }

    public long getAccessTokenTtlSeconds() {
        return accessTokenTtlSeconds;
    }
}
