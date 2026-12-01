package com.nearbite.order;

public record DeliveryAddressSnapshot(
        String label,
        double lat,
        double lng,
        String landmarkText,
        String fullText
) {
}
