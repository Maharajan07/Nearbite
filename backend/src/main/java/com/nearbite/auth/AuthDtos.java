package com.nearbite.auth;

import com.nearbite.user.UserRole;
import com.nearbite.vendor.ApprovalStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import java.util.UUID;

public final class AuthDtos {

    private AuthDtos() {
    }

    public record OtpRequest(
            @NotBlank(message = "Phone number is required")
            String phone
    ) {
    }

    public record OtpRequestResponse(
            String message,
            long expiresInSeconds
    ) {
    }

    public record OtpVerifyRequest(
            @NotBlank(message = "Phone number is required")
            String phone,

            @NotBlank(message = "OTP is required")
            @Pattern(regexp = "^\\d{6}$", message = "OTP must be 6 digits")
            String otp,

            String name,
            String language,
            UserRole role,
            String hotelName,
            String hotelAddress,
            Double hotelLat,
            Double hotelLng,
            String vehicleType,
            String vehicleNumber
    ) {
    }

    public record RefreshRequest(
            @NotBlank(message = "Refresh token is required")
            String refreshToken
    ) {
    }

    public record LogoutRequest(
            String refreshToken
    ) {
    }

    public record UserProfileResponse(
            UUID id,
            String phone,
            String name,
            UserRole role,
            String language,
            boolean active,
            UUID vendorId,
            ApprovalStatus vendorStatus,
            UUID deliveryPartnerId,
            ApprovalStatus deliveryPartnerStatus
    ) {
    }

    public record AuthResponse(
            String accessToken,
            String refreshToken,
            long expiresInSeconds,
            UserProfileResponse user
    ) {
    }
}
