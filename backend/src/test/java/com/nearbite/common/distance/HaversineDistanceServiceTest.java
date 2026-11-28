package com.nearbite.common.distance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import org.junit.jupiter.api.Test;

class HaversineDistanceServiceTest {

    private final HaversineDistanceService service = new HaversineDistanceService();

    @Test
    void zeroDistanceForSamePoint() {
        assertThat(service.distanceKm(13.0418, 80.2341, 13.0418, 80.2341)).isEqualTo(0.0);
    }

    @Test
    void computesReasonableCityDistance() {
        // Chennai T. Nagar (13.0418, 80.2341) to Adyar (13.0012, 80.2565) ~ 5.1 km
        double km = service.distanceKm(13.0418, 80.2341, 13.0012, 80.2565);
        assertThat(km).isCloseTo(5.12, within(0.25));
    }
}
