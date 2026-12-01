package com.nearbite.order;

import java.time.Instant;
import java.util.UUID;

public record OrderStatusChangedEvent(
        UUID orderId,
        String orderNumber,
        UUID customerId,
        UUID vendorId,
        OrderStatus fromStatus,
        OrderStatus toStatus,
        UUID changedBy,
        Instant changedAt,
        String note
) {
}
