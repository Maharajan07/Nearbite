package com.nearbite.delivery;

import com.nearbite.order.DeliveryAddressSnapshot;
import com.nearbite.order.OrderStatus;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class DeliveryDtos {

    private DeliveryDtos() {
    }

    public record ToggleOnlineRequest(
            boolean online,
            @DecimalMin("-90.0") @DecimalMax("90.0") Double lat,
            @DecimalMin("-180.0") @DecimalMax("180.0") Double lng
    ) {
    }

    public record LocationPointRequest(
            @DecimalMin("-90.0") @DecimalMax("90.0") double lat,
            @DecimalMin("-180.0") @DecimalMax("180.0") double lng,
            Instant recordedAt
    ) {
    }

    public record BatchLocationRequest(
            @NotEmpty @Size(max = 20) @Valid List<LocationPointRequest> points
    ) {
    }

    public record VerifyDeliveryCodeRequest(
            @NotBlank @Pattern(regexp = "^\\d{4}$", message = "Enter a valid 4-digit delivery code") String deliveryCode
    ) {
    }

    public record RiderOfferView(
            UUID orderId,
            String orderNumber,
            String vendorName,
            String hotelAddressText,
            double hotelLat,
            double hotelLng,
            double hotelDistanceKm,
            String dropAreaLabel,
            int earningsPaise,
            int itemCount,
            Instant readyAt
    ) {
    }

    public record RiderDeliveryView(
            UUID deliveryId,
            UUID orderId,
            String orderNumber,
            OrderStatus orderStatus,
            DeliveryStatus deliveryStatus,
            String vendorName,
            String hotelAddressText,
            String hotelPhone,
            double hotelLat,
            double hotelLng,
            String customerName,
            String customerPhone,
            DeliveryAddressSnapshot deliveryAddress,
            int totalPaise,
            int earningsPaise,
            int itemCount,
            List<String> itemSummaries,
            boolean deliveryCodeLocked,
            Instant assignedAt,
            Instant pickedUpAt,
            Instant deliveredAt
    ) {
    }

    public record RiderProfileView(
            UUID partnerId,
            String name,
            String phone,
            String vehicleType,
            String vehicleNumber,
            String status,
            boolean online,
            Double lastLat,
            Double lastLng,
            int todayEarningsPaise,
            int completedTodayCount,
            RiderDeliveryView activeDelivery
    ) {
    }
}
