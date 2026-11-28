package com.nearbite.common.health;

import java.time.Instant;

public record HealthResponse(
        String status,
        String brandName,
        String tamilName,
        String tagline,
        String database,
        String redis,
        Instant timestamp
) {
}
