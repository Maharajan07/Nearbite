package com.nearbite.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.nearbite.common.error.ApiException;
import com.nearbite.user.User;
import com.nearbite.user.UserRepository;
import com.nearbite.user.UserRole;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;

class RefreshTokenServiceTest {

    private RefreshTokenRepository repo;
    private UserRepository userRepo;
    private RefreshTokenService service;

    @BeforeEach
    void setUp() {
        repo = mock(RefreshTokenRepository.class);
        userRepo = mock(UserRepository.class);
        AuthProperties props = new AuthProperties(
                "unit-test-secret-at-least-32-bytes-long",
                900, 30, 300, 3, 5, 900, 30, 20, 900);
        service = new RefreshTokenService(repo, userRepo, props);
    }

    @Test
    void rotationIssuesNewTokenWithSliding30DayExpiry() {
        UUID userId = UUID.randomUUID();
        UUID familyId = UUID.randomUUID();
        String rawOld = "old-token-value";

        RefreshToken existing = new RefreshToken();
        existing.setId(UUID.randomUUID());
        existing.setUserId(userId);
        existing.setFamilyId(familyId);
        existing.setTokenHash(OtpService.sha256(rawOld));
        existing.setExpiresAt(Instant.now().plus(2, ChronoUnit.DAYS));

        User user = new User();
        user.setId(userId);
        user.setPhone("+919876543210");
        user.setName("Karthik");
        user.setRole(UserRole.CUSTOMER);
        user.setActive(true);

        when(repo.findByTokenHash(OtpService.sha256(rawOld))).thenReturn(Optional.of(existing));
        when(userRepo.findById(userId)).thenReturn(Optional.of(user));
        when(repo.save(any(RefreshToken.class))).thenAnswer(inv -> {
            RefreshToken saved = inv.getArgument(0);
            if (saved.getId() == null) saved.setId(UUID.randomUUID());
            return saved;
        });

        RefreshTokenService.RotationResult result = service.rotate(rawOld);
        assertThat(result.newRefreshToken()).isNotBlank().isNotEqualTo(rawOld);

        ArgumentCaptor<RefreshToken> captor = ArgumentCaptor.forClass(RefreshToken.class);
        verify(repo, org.mockito.Mockito.times(2)).save(captor.capture());
        RefreshToken replacement = captor.getAllValues().get(0);
        assertThat(replacement.getFamilyId()).isEqualTo(familyId);
        assertThat(replacement.getExpiresAt()).isAfter(Instant.now().plus(29, ChronoUnit.DAYS));
    }

    @Test
    void reuseOfRevokedTokenRevokesEntireFamily() {
        UUID familyId = UUID.randomUUID();
        String replayed = "already-rotated";

        RefreshToken existing = new RefreshToken();
        existing.setId(UUID.randomUUID());
        existing.setUserId(UUID.randomUUID());
        existing.setFamilyId(familyId);
        existing.setTokenHash(OtpService.sha256(replayed));
        existing.setExpiresAt(Instant.now().plus(20, ChronoUnit.DAYS));
        existing.setRevokedAt(Instant.now().minus(1, ChronoUnit.MINUTES));

        when(repo.findByTokenHash(OtpService.sha256(replayed))).thenReturn(Optional.of(existing));

        assertThatThrownBy(() -> service.rotate(replayed))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> {
                    ApiException apiEx = (ApiException) ex;
                    assertThat(apiEx.getStatus()).isEqualTo(HttpStatus.UNAUTHORIZED);
                    assertThat(apiEx.getCode()).isEqualTo("TOKEN_REUSE_DETECTED");
                });

        verify(repo).revokeFamily(eq(familyId), any(Instant.class));
    }
}
