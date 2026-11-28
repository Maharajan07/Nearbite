package com.nearbite.auth;

import com.nearbite.common.error.ApiException;
import com.nearbite.delivery.DeliveryPartner;
import com.nearbite.delivery.DeliveryPartnerRepository;
import com.nearbite.user.User;
import com.nearbite.user.UserRepository;
import com.nearbite.user.UserRole;
import com.nearbite.vendor.ApprovalStatus;
import com.nearbite.vendor.Vendor;
import com.nearbite.vendor.VendorRepository;
import com.nearbite.vendor.VendorType;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

    private final OtpService otpService;
    private final JwtService jwtService;
    private final RefreshTokenService refreshTokenService;
    private final UserRepository userRepository;
    private final VendorRepository vendorRepository;
    private final DeliveryPartnerRepository deliveryPartnerRepository;
    private final AuthProperties authProperties;
    private final double defaultLat;
    private final double defaultLng;

    public AuthService(
            OtpService otpService,
            JwtService jwtService,
            RefreshTokenService refreshTokenService,
            UserRepository userRepository,
            VendorRepository vendorRepository,
            DeliveryPartnerRepository deliveryPartnerRepository,
            AuthProperties authProperties,
            @Value("${nearbite.seed.center-lat:13.0418}") double defaultLat,
            @Value("${nearbite.seed.center-lng:80.2341}") double defaultLng) {
        this.otpService = otpService;
        this.jwtService = jwtService;
        this.refreshTokenService = refreshTokenService;
        this.userRepository = userRepository;
        this.vendorRepository = vendorRepository;
        this.deliveryPartnerRepository = deliveryPartnerRepository;
        this.authProperties = authProperties;
        this.defaultLat = defaultLat;
        this.defaultLng = defaultLng;
    }

    public AuthDtos.OtpRequestResponse requestOtp(String rawPhone, String clientIp) {
        otpService.requestOtp(rawPhone, clientIp);
        return new AuthDtos.OtpRequestResponse("OTP sent", authProperties.otpTtlSeconds());
    }

    @Transactional
    public AuthDtos.AuthResponse verifyOtp(AuthDtos.OtpVerifyRequest request) {
        String phone = PhoneNormalizer.normalize(request.phone());
        otpService.verifyOtp(phone, request.otp());

        User user = userRepository.findByPhone(phone)
                .orElseGet(() -> registerNewUser(phone, request));

        if (!user.isActive()) {
            throw new ApiException(HttpStatus.FORBIDDEN, "ACCOUNT_DISABLED", "Account is disabled");
        }

        String accessToken = jwtService.generateAccessToken(user);
        String refreshToken = refreshTokenService.issueNewFamily(user.getId());
        return new AuthDtos.AuthResponse(
                accessToken,
                refreshToken,
                jwtService.getAccessTokenTtlSeconds(),
                toProfile(user));
    }

    public AuthDtos.AuthResponse refresh(String rawRefreshToken) {
        RefreshTokenService.RotationResult result = refreshTokenService.rotate(rawRefreshToken);
        String accessToken = jwtService.generateAccessToken(result.user());
        return new AuthDtos.AuthResponse(
                accessToken,
                result.newRefreshToken(),
                jwtService.getAccessTokenTtlSeconds(),
                toProfile(result.user()));
    }

    public void logout(String rawRefreshToken) {
        refreshTokenService.revokeByToken(rawRefreshToken);
    }

    @Transactional(readOnly = true)
    public AuthDtos.UserProfileResponse getProfile(UUID userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "USER_NOT_FOUND", "User not found"));
        return toProfile(user);
    }

    private User registerNewUser(String phone, AuthDtos.OtpVerifyRequest req) {
        UserRole role = req.role() != null ? req.role() : UserRole.CUSTOMER;
        if (role == UserRole.ADMIN) {
            throw new ApiException(HttpStatus.FORBIDDEN, "ADMIN_SELF_REGISTER_FORBIDDEN", "Cannot self-register as ADMIN");
        }

        String name = req.name() != null && !req.name().isBlank()
                ? req.name().trim()
                : "Nearbite User";
        String lang = "en".equalsIgnoreCase(req.language()) ? "en" : "ta";

        User user = new User();
        user.setPhone(phone);
        user.setName(name);
        user.setRole(role);
        user.setLanguage(lang);
        user.setActive(true);
        user = userRepository.save(user);

        if (role == UserRole.HOTEL_OWNER) {
            if (req.hotelName() == null || req.hotelName().isBlank()
                    || req.hotelAddress() == null || req.hotelAddress().isBlank()) {
                throw new ApiException(
                        HttpStatus.BAD_REQUEST,
                        "HOTEL_DETAILS_REQUIRED",
                        "Hotel name and address are required for Hotel Partner registration");
            }
            Vendor vendor = new Vendor();
            vendor.setOwnerUserId(user.getId());
            vendor.setVendorType(VendorType.FOOD);
            vendor.setName(req.hotelName().trim());
            vendor.setPhone(phone);
            vendor.setAddressText(req.hotelAddress().trim());
            vendor.setLat(req.hotelLat() != null ? req.hotelLat() : defaultLat);
            vendor.setLng(req.hotelLng() != null ? req.hotelLng() : defaultLng);
            vendor.setStatus(ApprovalStatus.PENDING);
            vendor.setOpen(false);
            vendorRepository.save(vendor);
        } else if (role == UserRole.DELIVERY_PARTNER) {
            if (req.vehicleType() == null || req.vehicleType().isBlank()
                    || req.vehicleNumber() == null || req.vehicleNumber().isBlank()) {
                throw new ApiException(
                        HttpStatus.BAD_REQUEST,
                        "RIDER_DETAILS_REQUIRED",
                        "Vehicle type and vehicle number are required for Delivery Partner registration");
            }
            DeliveryPartner partner = new DeliveryPartner();
            partner.setUserId(user.getId());
            partner.setVehicleType(req.vehicleType().trim());
            partner.setVehicleNumber(req.vehicleNumber().trim().toUpperCase());
            partner.setStatus(ApprovalStatus.PENDING);
            partner.setOnline(false);
            deliveryPartnerRepository.save(partner);
        }

        return user;
    }

    private AuthDtos.UserProfileResponse toProfile(User user) {
        Optional<Vendor> vendor = user.getRole() == UserRole.HOTEL_OWNER
                ? vendorRepository.findFirstByOwnerUserId(user.getId())
                : Optional.empty();
        Optional<DeliveryPartner> partner = user.getRole() == UserRole.DELIVERY_PARTNER
                ? deliveryPartnerRepository.findByUserId(user.getId())
                : Optional.empty();

        return new AuthDtos.UserProfileResponse(
                user.getId(),
                user.getPhone(),
                user.getName(),
                user.getRole(),
                user.getLanguage(),
                user.isActive(),
                vendor.map(Vendor::getId).orElse(null),
                vendor.map(Vendor::getStatus).orElse(null),
                partner.map(DeliveryPartner::getId).orElse(null),
                partner.map(DeliveryPartner::getStatus).orElse(null));
    }
}
