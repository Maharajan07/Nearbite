package com.nearbite.common.seed;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "nearbite.seed")
public record SeedProperties(
        String adminPhone,
        String adminName,
        double centerLat,
        double centerLng
) {
}
