package com.nearbite.auth;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "nearbite.auth")
public record AuthProperties(
        String jwtSecret,
        long accessTokenTtlSeconds,
        long refreshTokenTtlDays,
        long otpTtlSeconds,
        int otpMaxAttempts,
        int otpPhoneMaxRequests,
        long otpPhoneWindowSeconds,
        long otpPhoneCooldownSeconds,
        int otpIpMaxRequests,
        long otpIpWindowSeconds
) {
}
