package com.nearbite.auth;

import com.nearbite.common.error.ApiException;
import com.nearbite.user.User;
import com.nearbite.user.UserRepository;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RefreshTokenService {

    private static final Logger log = LoggerFactory.getLogger(RefreshTokenService.class);

    public record RotationResult(User user, String newRefreshToken) {
    }

    private final RefreshTokenRepository refreshTokenRepository;
    private final UserRepository userRepository;
    private final AuthProperties authProperties;
    private final SecureRandom secureRandom = new SecureRandom();

    public RefreshTokenService(
            RefreshTokenRepository refreshTokenRepository,
            UserRepository userRepository,
            AuthProperties authProperties) {
        this.refreshTokenRepository = refreshTokenRepository;
        this.userRepository = userRepository;
        this.authProperties = authProperties;
    }

    @Transactional
    public String issueNewFamily(UUID userId) {
        return createToken(userId, UUID.randomUUID());
    }

    @Transactional(noRollbackFor = ApiException.class)
    public RotationResult rotate(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_REFRESH_TOKEN", "Refresh token is required");
        }

        String hash = OtpService.sha256(rawToken);
        RefreshToken existing = refreshTokenRepository.findByTokenHash(hash)
                .orElseThrow(() -> new ApiException(
                        HttpStatus.UNAUTHORIZED,
                        "INVALID_REFRESH_TOKEN",
                        "Invalid refresh token"));

        Instant now = Instant.now();
        if (existing.getRevokedAt() != null) {
            // Reuse detection: a previously rotated/revoked token was presented again.
            // Revoke the entire token family immediately and keep the revocation persisted.
            refreshTokenRepository.revokeFamily(existing.getFamilyId(), now);
            log.warn("Refresh token reuse detected for userId={} familyId={}; entire family revoked",
                    existing.getUserId(), existing.getFamilyId());
            throw new ApiException(
                    HttpStatus.UNAUTHORIZED,
                    "TOKEN_REUSE_DETECTED",
                    "Session invalidated due to token reuse. Please sign in again.");
        }

        if (existing.getExpiresAt().isBefore(now)) {
            refreshTokenRepository.revokeFamily(existing.getFamilyId(), now);
            throw new ApiException(
                    HttpStatus.UNAUTHORIZED,
                    "REFRESH_TOKEN_EXPIRED",
                    "Refresh token expired. Please sign in again.");
        }

        User user = userRepository.findById(existing.getUserId())
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "USER_NOT_FOUND", "User not found"));

        if (!user.isActive()) {
            refreshTokenRepository.revokeFamily(existing.getFamilyId(), now);
            throw new ApiException(HttpStatus.FORBIDDEN, "ACCOUNT_DISABLED", "Account is disabled");
        }

        String nextRawToken = generateOpaqueToken();
        RefreshToken replacement = new RefreshToken();
        replacement.setUserId(user.getId());
        replacement.setFamilyId(existing.getFamilyId());
        replacement.setTokenHash(OtpService.sha256(nextRawToken));
        replacement.setExpiresAt(now.plus(authProperties.refreshTokenTtlDays(), ChronoUnit.DAYS));
        replacement = refreshTokenRepository.save(replacement);

        existing.setRevokedAt(now);
        existing.setReplacedById(replacement.getId());
        refreshTokenRepository.save(existing);

        return new RotationResult(user, nextRawToken);
    }

    @Transactional
    public void revokeByToken(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) {
            return;
        }
        String hash = OtpService.sha256(rawToken);
        refreshTokenRepository.findByTokenHash(hash).ifPresent(token ->
                refreshTokenRepository.revokeFamily(token.getFamilyId(), Instant.now()));
    }

    private String createToken(UUID userId, UUID familyId) {
        String raw = generateOpaqueToken();
        RefreshToken entity = new RefreshToken();
        entity.setUserId(userId);
        entity.setFamilyId(familyId);
        entity.setTokenHash(OtpService.sha256(raw));
        entity.setExpiresAt(Instant.now().plus(authProperties.refreshTokenTtlDays(), ChronoUnit.DAYS));
        refreshTokenRepository.save(entity);
        return raw;
    }

    private String generateOpaqueToken() {
        byte[] bytes = new byte[32];
        secureRandom.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
