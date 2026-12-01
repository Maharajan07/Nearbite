package com.nearbite.order;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class OrderDtos {

    private OrderDtos() {
    }

    public record OrderLineRequest(
            @NotNull UUID menuItemId,
            @Min(1) @Max(50) int quantity,
            Integer expectedUnitPricePaise
    ) {
    }

    public record InlineAddressRequest(
            @NotBlank @Size(min = 1, max = 50) String label,
            @DecimalMin("-90.0") @DecimalMax("90.0") double lat,
            @DecimalMin("-180.0") @DecimalMax("180.0") double lng,
            @NotBlank @Size(min = 3, max = 255) String landmarkText,
            @Size(max = 500) String fullText
    ) {
    }

    public record QuoteOrderRequest(
            @NotNull UUID vendorId,
            UUID addressId,
            @Valid InlineAddressRequest address,
            @NotEmpty @Valid List<OrderLineRequest> items
    ) {
    }

    public record PlaceOrderRequest(
            @NotNull UUID vendorId,
            UUID addressId,
            @Valid InlineAddressRequest address,
            @NotEmpty @Valid List<OrderLineRequest> items,
            PaymentMethod paymentMethod
    ) {
    }

    public record CancelOrderRequest(
            @Size(max = 500) String reason
    ) {
    }

    public record VerifiedCartItemView(
            UUID menuItemId,
            String name,
            int currentPricePaise,
            int quantity,
            int lineTotalPaise,
            boolean available,
            boolean priceChanged,
            boolean isVeg,
            String imageThumbUrl
    ) {
    }

    public record OrderQuoteResponse(
            UUID vendorId,
            String vendorName,
            boolean hotelOpen,
            boolean withinRadius,
            double distanceKm,
            double maxRadiusKm,
            int minOrderAmountPaise,
            boolean minOrderMet,
            int subtotalPaise,
            int deliveryFeePaise,
            int totalPaise,
            boolean hasChanges,
            List<VerifiedCartItemView> items
    ) {
    }

    public record OrderItemView(
            UUID id,
            UUID menuItemId,
            String nameSnapshot,
            int unitPricePaiseSnapshot,
            int quantity,
            int lineTotalPaise
    ) {
    }

    public record OrderStatusHistoryView(
            OrderStatus fromStatus,
            OrderStatus toStatus,
            Instant changedAt,
            String note
    ) {
    }

    public record AssignedRiderView(
            UUID partnerId,
            String name,
            String phone,
            String vehicleType,
            String vehicleNumber
    ) {
    }

    public record RiderLocationView(
            double lat,
            double lng,
            Instant updatedAt
    ) {
    }

    public record OrderResponse(
            UUID id,
            String orderNumber,
            UUID customerId,
            UUID vendorId,
            String vendorName,
            DeliveryAddressSnapshot deliveryAddress,
            OrderStatus status,
            PaymentMethod paymentMethod,
            PaymentStatus paymentStatus,
            int subtotalPaise,
            int deliveryFeePaise,
            int totalPaise,
            String deliveryCode,
            Instant placedAt,
            Instant acceptedAt,
            Instant readyAt,
            Instant pickedUpAt,
            Instant deliveredAt,
            String cancelledReason,
            int etaMinutes,
            boolean deliveryCodeLocked,
            AssignedRiderView assignedRider,
            RiderLocationView currentLocation,
            List<OrderItemView> items,
            List<OrderStatusHistoryView> history
    ) {
    }
}
