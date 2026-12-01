package com.nearbite.delivery;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nearbite.common.distance.DistanceService;
import com.nearbite.common.error.ApiException;
import com.nearbite.notification.OrderRealtimeNotifier;
import com.nearbite.order.OrderDtos;
import com.nearbite.vendor.ApprovalStatus;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RiderLocationService {

    private static final String KEY_PREFIX = "rider:loc:order:";
    private static final Duration LOCATION_TTL = Duration.ofSeconds(120);
    private static final double MAX_REALISTIC_SPEED_KMH = 150.0;
    private static final double MIN_JUMP_CHECK_KM = 0.3;

    private final StringRedisTemplate redis;
    private final ObjectMapper objectMapper;
    private final DistanceService distanceService;
    private final DeliveryPartnerRepository partnerRepository;
    private final DeliveryRepository deliveryRepository;
    private final OrderRealtimeNotifier notifier;
    private final Clock clock;

    public RiderLocationService(
            StringRedisTemplate redis,
            ObjectMapper objectMapper,
            DistanceService distanceService,
            DeliveryPartnerRepository partnerRepository,
            DeliveryRepository deliveryRepository,
            OrderRealtimeNotifier notifier,
            Clock clock) {
        this.redis = redis;
        this.objectMapper = objectMapper;
        this.distanceService = distanceService;
        this.partnerRepository = partnerRepository;
        this.deliveryRepository = deliveryRepository;
        this.notifier = notifier;
        this.clock = clock;
    }

    @Transactional
    public OrderDtos.RiderLocationView recordLocationBatch(
            UUID riderUserId,
            UUID orderId,
            List<DeliveryDtos.LocationPointRequest> rawPoints) {
        if (rawPoints == null || rawPoints.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "EMPTY_LOCATION_BATCH", "Location points required");
        }

        DeliveryPartner partner = partnerRepository.findByUserId(riderUserId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "RIDER_NOT_FOUND", "Rider profile not found"));
        if (partner.getStatus() != ApprovalStatus.APPROVED) {
            throw new ApiException(HttpStatus.FORBIDDEN, "RIDER_NOT_APPROVED", "Rider account is not approved");
        }

        Delivery delivery = deliveryRepository.findByOrderId(orderId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "DELIVERY_NOT_FOUND", "Delivery not found"));
        if (!partner.getId().equals(delivery.getPartnerId())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "OWNERSHIP_VIOLATION", "This delivery belongs to another rider");
        }
        if (delivery.getStatus() != DeliveryStatus.ASSIGNED && delivery.getStatus() != DeliveryStatus.PICKED_UP) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    "DELIVERY_NOT_ACTIVE",
                    "Location sharing is allowed only while a delivery is active");
        }

        List<DeliveryDtos.LocationPointRequest> points = rawPoints.stream()
                .sorted(Comparator.comparing(
                        p -> p.recordedAt() != null ? p.recordedAt() : clock.instant()))
                .toList();

        OrderDtos.RiderLocationView previous = getOrderLocation(orderId);
        OrderDtos.RiderLocationView latest = null;

        for (DeliveryDtos.LocationPointRequest point : points) {
            validateCoordinates(point.lat(), point.lng());
            Instant recordedAt = point.recordedAt() != null ? point.recordedAt() : clock.instant();

            if (previous != null) {
                double distKm = distanceService.distanceKm(previous.lat(), previous.lng(), point.lat(), point.lng());
                long elapsedSeconds = Math.max(1L, Duration.between(previous.updatedAt(), recordedAt).getSeconds());
                double impliedKmh = (distKm / elapsedSeconds) * 3600.0;
                if (distKm > MIN_JUMP_CHECK_KM && impliedKmh > MAX_REALISTIC_SPEED_KMH) {
                    throw new ApiException(
                            HttpStatus.UNPROCESSABLE_ENTITY,
                            "IMPOSSIBLE_LOCATION_JUMP",
                            "Location update rejected: unrealistic travel speed detected");
                }
            }

            latest = new OrderDtos.RiderLocationView(point.lat(), point.lng(), recordedAt);
            previous = latest;
        }

        if (latest == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "EMPTY_LOCATION_BATCH", "Location points required");
        }

        saveOrderLocation(orderId, latest);
        partner.setLastLat(latest.lat());
        partner.setLastLng(latest.lng());
        partner.setLastLocationAt(latest.updatedAt());
        partnerRepository.save(partner);

        notifier.notifyOrderLocation(orderId, latest);
        return latest;
    }

    public OrderDtos.RiderLocationView getOrderLocation(UUID orderId) {
        String raw = redis.opsForValue().get(KEY_PREFIX + orderId);
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return objectMapper.readValue(raw, OrderDtos.RiderLocationView.class);
        } catch (JsonProcessingException ex) {
            return null;
        }
    }

    public void clearForOrder(UUID orderId) {
        redis.delete(KEY_PREFIX + orderId);
    }

    private void saveOrderLocation(UUID orderId, OrderDtos.RiderLocationView location) {
        try {
            redis.opsForValue().set(
                    KEY_PREFIX + orderId,
                    objectMapper.writeValueAsString(location),
                    LOCATION_TTL);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Could not serialize rider location", ex);
        }
    }

    private void validateCoordinates(double lat, double lng) {
        if (!Double.isFinite(lat) || lat < -90.0 || lat > 90.0
                || !Double.isFinite(lng) || lng < -180.0 || lng > 180.0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_COORDINATES", "Invalid GPS coordinates");
        }
    }
}
