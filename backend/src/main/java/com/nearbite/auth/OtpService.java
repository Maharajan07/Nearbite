package com.nearbite.auth;

import com.nearbite.common.error.ApiException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.HexFormat;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

@Service
public class OtpService {

    private static final String OTP_PREFIX = "otp:code:";
    private static final String ATTEMPTS_PREFIX = "otp:attempts:";
    private static final String COOLDOWN_PREFIX = "otp:cooldown:";
    private static final String PHONE_RL_PREFIX = "otp:rl:phone:";
    private static final String IP_RL_PREFIX = "otp:rl:ip:";

    private final StringRedisTemplate redis;
    private final SmsProvider smsProvider;
    private final AuthProperties props;
    private final SecureRandom secureRandom = new SecureRandom();

    public OtpService(StringRedisTemplate redis, SmsProvider smsProvider, AuthProperties props) {
        this.redis = redis;
        this.smsProvider = smsProvider;
        this.props = props;
    }

    public void requestOtp(String rawPhone, String clientIp) {
        String phone = PhoneNormalizer.normalize(rawPhone);
        String ipKey = IP_RL_PREFIX + (clientIp == null || clientIp.isBlank() ? "unknown" : clientIp);

        enforceRateLimit(ipKey, props.otpIpMaxRequests(), props.otpIpWindowSeconds(),
                "Too many OTP requests from this network. Please wait before trying again.");
        enforceCooldown(phone);
        enforceRateLimit(PHONE_RL_PREFIX + phone, props.otpPhoneMaxRequests(), props.otpPhoneWindowSeconds(),
                "Too many OTP requests for this phone number. Please try again later.");

        String otp = String.format("%06d", secureRandom.nextInt(1_000_000));
        String otpHash = sha256(phone + ":" + otp);

        redis.opsForValue().set(OTP_PREFIX + phone, otpHash, Duration.ofSeconds(props.otpTtlSeconds()));
        redis.opsForValue().set(ATTEMPTS_PREFIX + phone, "0", Duration.ofSeconds(props.otpTtlSeconds()));
        if (props.otpPhoneCooldownSeconds() > 0) {
            redis.opsForValue().set(COOLDOWN_PREFIX + phone, "1", Duration.ofSeconds(props.otpPhoneCooldownSeconds()));
        }

        smsProvider.sendOtp(phone, otp);
    }

    public void verifyOtp(String rawPhone, String otp) {
        String phone = PhoneNormalizer.normalize(rawPhone);
        if (otp == null || !otp.matches("^\\d{6}$")) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_OTP_FORMAT", "OTP must be 6 digits");
        }

        String codeKey = OTP_PREFIX + phone;
        String attemptsKey = ATTEMPTS_PREFIX + phone;
        String storedHash = redis.opsForValue().get(codeKey);
        if (storedHash == null) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "OTP_EXPIRED", "OTP expired or not requested");
        }

        String candidateHash = sha256(phone + ":" + otp);
        if (MessageDigest.isEqual(
                storedHash.getBytes(StandardCharsets.UTF_8),
                candidateHash.getBytes(StandardCharsets.UTF_8))) {
            redis.delete(codeKey);
            redis.delete(attemptsKey);
            return;
        }

        Long attempts = redis.opsForValue().increment(attemptsKey);
        if (attempts != null && attempts >= props.otpMaxAttempts()) {
            redis.delete(codeKey);
            redis.delete(attemptsKey);
            throw new ApiException(
                    HttpStatus.UNAUTHORIZED,
                    "OTP_ATTEMPTS_EXCEEDED",
                    "Maximum OTP attempts exceeded. Please request a new OTP.");
        }

        int remaining = props.otpMaxAttempts() - (attempts == null ? 1 : attempts.intValue());
        throw new ApiException(
                HttpStatus.UNAUTHORIZED,
                "INVALID_OTP",
                "Incorrect OTP. " + Math.max(0, remaining) + " attempt(s) remaining.");
    }

    private void enforceCooldown(String phone) {
        if (props.otpPhoneCooldownSeconds() <= 0) {
            return;
        }
        String key = COOLDOWN_PREFIX + phone;
        Boolean exists = redis.hasKey(key);
        if (Boolean.TRUE.equals(exists)) {
            Long ttl = redis.getExpire(key);
            long retryAfter = ttl != null && ttl > 0 ? ttl : props.otpPhoneCooldownSeconds();
            throw new ApiException(
                    HttpStatus.TOO_MANY_REQUESTS,
                    "OTP_COOLDOWN",
                    "Please wait " + retryAfter + " seconds before requesting another OTP.",
                    retryAfter);
        }
    }

    private void enforceRateLimit(String key, int maxRequests, long windowSeconds, String message) {
        Long count = redis.opsForValue().increment(key);
        if (count != null && count == 1L) {
            redis.expire(key, Duration.ofSeconds(windowSeconds));
        }
        if (count != null && count > maxRequests) {
            Long ttl = redis.getExpire(key);
            long retryAfter = ttl != null && ttl > 0 ? ttl : windowSeconds;
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "RATE_LIMITED", message, retryAfter);
        }
    }

    static String sha256(String input) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(input.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }
}
