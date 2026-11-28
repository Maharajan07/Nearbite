package com.nearbite.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.nearbite.common.error.ApiException;
import java.time.Duration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.http.HttpStatus;

class OtpServiceTest {

    private StringRedisTemplate redis;
    private ValueOperations<String, String> valueOps;
    private SmsProvider smsProvider;
    private OtpService otpService;

    @SuppressWarnings("unchecked")
    @BeforeEach
    void setUp() {
        redis = mock(StringRedisTemplate.class);
        valueOps = mock(ValueOperations.class);
        smsProvider = mock(SmsProvider.class);
        when(redis.opsForValue()).thenReturn(valueOps);

        AuthProperties props = new AuthProperties(
                "unit-test-secret-at-least-32-bytes-long",
                900, 30, 300, 3, 5, 900, 30, 20, 900);
        otpService = new OtpService(redis, smsProvider, props);
    }

    @Test
    void generatesSixDigitOtpAndStoresHashInRedis() {
        when(valueOps.increment("otp:rl:ip:127.0.0.1")).thenReturn(1L);
        when(valueOps.increment("otp:rl:phone:+919876543210")).thenReturn(1L);
        when(redis.hasKey("otp:cooldown:+919876543210")).thenReturn(false);

        otpService.requestOtp("9876543210", "127.0.0.1");

        ArgumentCaptor<String> otpCaptor = ArgumentCaptor.forClass(String.class);
        verify(smsProvider).sendOtp(eq("+919876543210"), otpCaptor.capture());
        String otp = otpCaptor.getValue();
        assertThat(otp).matches("^\\d{6}$");

        ArgumentCaptor<String> storedCaptor = ArgumentCaptor.forClass(String.class);
        verify(valueOps).set(eq("otp:code:+919876543210"), storedCaptor.capture(), eq(Duration.ofSeconds(300)));
        assertThat(storedCaptor.getValue()).isNotEqualTo(otp);
        assertThat(storedCaptor.getValue()).hasSize(64);
    }

    @Test
    void enforcesPhoneRateLimit() {
        when(valueOps.increment("otp:rl:ip:127.0.0.1")).thenReturn(1L);
        when(redis.hasKey("otp:cooldown:+919876543210")).thenReturn(false);
        when(valueOps.increment("otp:rl:phone:+919876543210")).thenReturn(6L);
        when(redis.getExpire("otp:rl:phone:+919876543210")).thenReturn(600L);

        assertThatThrownBy(() -> otpService.requestOtp("+919876543210", "127.0.0.1"))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> {
                    ApiException apiEx = (ApiException) ex;
                    assertThat(apiEx.getStatus()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS);
                    assertThat(apiEx.getCode()).isEqualTo("RATE_LIMITED");
                });
    }

    @Test
    void enforcesIpRateLimit() {
        when(valueOps.increment("otp:rl:ip:10.0.0.5")).thenReturn(21L);
        when(redis.getExpire("otp:rl:ip:10.0.0.5")).thenReturn(450L);

        assertThatThrownBy(() -> otpService.requestOtp("+919876543210", "10.0.0.5"))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> {
                    ApiException apiEx = (ApiException) ex;
                    assertThat(apiEx.getStatus()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS);
                    assertThat(apiEx.getCode()).isEqualTo("RATE_LIMITED");
                });
    }

    @Test
    void invalidatesOtpOnThirdFailedAttempt() {
        String validHash = OtpService.sha256("+919876543210:123456");
        when(valueOps.get("otp:code:+919876543210")).thenReturn(validHash);
        when(valueOps.increment("otp:attempts:+919876543210")).thenReturn(3L);

        assertThatThrownBy(() -> otpService.verifyOtp("+919876543210", "999999"))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getCode()).isEqualTo("OTP_ATTEMPTS_EXCEEDED"));

        verify(redis).delete("otp:code:+919876543210");
        verify(redis).delete("otp:attempts:+919876543210");
    }

    @Test
    void verifiesMatchingOtpAndDeletesRedisKeys() {
        String validHash = OtpService.sha256("+919876543210:654321");
        when(valueOps.get("otp:code:+919876543210")).thenReturn(validHash);

        otpService.verifyOtp("9876543210", "654321");

        verify(redis).delete("otp:code:+919876543210");
        verify(redis).delete("otp:attempts:+919876543210");
    }
}
