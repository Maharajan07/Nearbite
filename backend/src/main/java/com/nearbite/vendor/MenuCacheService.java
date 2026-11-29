package com.nearbite.vendor;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Duration;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

@Service
public class MenuCacheService {

    private static final String HOTEL_MENU_PREFIX = "cache:hotel:menu:";
    private static final Duration MENU_TTL = Duration.ofSeconds(60);

    private final StringRedisTemplate redis;
    private final ObjectMapper objectMapper;

    public MenuCacheService(StringRedisTemplate redis, ObjectMapper objectMapper) {
        this.redis = redis;
        this.objectMapper = objectMapper;
    }

    public <T> Optional<T> getHotelMenu(UUID vendorId, Class<T> type) {
        try {
            String raw = redis.opsForValue().get(HOTEL_MENU_PREFIX + vendorId);
            if (raw == null) {
                return Optional.empty();
            }
            return Optional.of(objectMapper.readValue(raw, type));
        } catch (Exception ex) {
            return Optional.empty();
        }
    }

    public void putHotelMenu(UUID vendorId, Object payload) {
        try {
            redis.opsForValue().set(HOTEL_MENU_PREFIX + vendorId, objectMapper.writeValueAsString(payload), MENU_TTL);
        } catch (Exception ignored) {
            // Cache write failures should never break live reads.
        }
    }

    public void evictHotelMenu(UUID vendorId) {
        try {
            redis.delete(HOTEL_MENU_PREFIX + vendorId);
        } catch (Exception ignored) {
            // Best-effort eviction
        }
    }
}
