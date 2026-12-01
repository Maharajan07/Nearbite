package com.nearbite.order;

import com.nearbite.common.error.ApiException;
import java.time.Duration;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

@Service
public class OrderRateLimiter {

    private static final String PREFIX = "order:rl:user:";

    private final StringRedisTemplate redis;
    private final int maxOrdersPerWindow;
    private final long windowSeconds;

    public OrderRateLimiter(
            StringRedisTemplate redis,
            @Value("${nearbite.order.max-requests-per-minute:10}") int maxOrdersPerWindow,
            @Value("${nearbite.order.rate-window-seconds:60}") long windowSeconds) {
        this.redis = redis;
        this.maxOrdersPerWindow = maxOrdersPerWindow;
        this.windowSeconds = windowSeconds;
    }

    public void checkAllowed(UUID customerId) {
        String key = PREFIX + customerId;
        Long count = redis.opsForValue().increment(key);
        if (count != null && count == 1L) {
            redis.expire(key, Duration.ofSeconds(windowSeconds));
        }
        if (count != null && count > maxOrdersPerWindow) {
            Long ttl = redis.getExpire(key);
            long retryAfter = ttl != null && ttl > 0 ? ttl : windowSeconds;
            throw new ApiException(
                    HttpStatus.TOO_MANY_REQUESTS,
                    "ORDER_RATE_LIMITED",
                    "Too many order requests. Please wait a moment and try again.",
                    retryAfter);
        }
    }
}
