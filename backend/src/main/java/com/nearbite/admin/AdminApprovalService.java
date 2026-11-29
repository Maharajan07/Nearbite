package com.nearbite.admin;

import com.nearbite.common.error.ApiException;
import com.nearbite.delivery.DeliveryPartner;
import com.nearbite.delivery.DeliveryPartnerRepository;
import com.nearbite.user.User;
import com.nearbite.user.UserRepository;
import com.nearbite.vendor.ApprovalStatus;
import com.nearbite.vendor.MenuCacheService;
import com.nearbite.vendor.Vendor;
import com.nearbite.vendor.VendorRepository;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AdminApprovalService {

    public record VendorApprovalView(
            UUID id,
            String name,
            String phone,
            String addressText,
            ApprovalStatus status,
            boolean isOpen,
            String ownerName,
            Instant createdAt
    ) {
    }

    public record RiderApprovalView(
            UUID id,
            UUID userId,
            String name,
            String phone,
            String vehicleType,
            String vehicleNumber,
            ApprovalStatus status,
            boolean isOnline,
            Instant createdAt
    ) {
    }

    public record ApprovalsOverview(
            List<VendorApprovalView> vendors,
            List<RiderApprovalView> riders
    ) {
    }

    private final VendorRepository vendorRepository;
    private final DeliveryPartnerRepository deliveryPartnerRepository;
    private final UserRepository userRepository;
    private final MenuCacheService menuCacheService;

    public AdminApprovalService(
            VendorRepository vendorRepository,
            DeliveryPartnerRepository deliveryPartnerRepository,
            UserRepository userRepository,
            MenuCacheService menuCacheService) {
        this.vendorRepository = vendorRepository;
        this.deliveryPartnerRepository = deliveryPartnerRepository;
        this.userRepository = userRepository;
        this.menuCacheService = menuCacheService;
    }

    @Transactional(readOnly = true)
    public ApprovalsOverview listApprovals(ApprovalStatus status) {
        List<Vendor> vendors = status != null
                ? vendorRepository.findByStatusOrderByCreatedAtDesc(status)
                : vendorRepository.findAllByOrderByCreatedAtDesc();
        List<DeliveryPartner> riders = status != null
                ? deliveryPartnerRepository.findByStatusOrderByCreatedAtDesc(status)
                : deliveryPartnerRepository.findAllByOrderByCreatedAtDesc();

        Map<UUID, User> usersById = userRepository.findAll().stream()
                .collect(Collectors.toMap(User::getId, Function.identity()));

        List<VendorApprovalView> vendorViews = vendors.stream()
                .map(v -> {
                    User owner = usersById.get(v.getOwnerUserId());
                    return new VendorApprovalView(
                            v.getId(),
                            v.getName(),
                            v.getPhone(),
                            v.getAddressText(),
                            v.getStatus(),
                            v.isOpen(),
                            owner != null ? owner.getName() : "Owner",
                            v.getCreatedAt());
                })
                .toList();

        List<RiderApprovalView> riderViews = riders.stream()
                .map(r -> {
                    User riderUser = usersById.get(r.getUserId());
                    return new RiderApprovalView(
                            r.getId(),
                            r.getUserId(),
                            riderUser != null ? riderUser.getName() : "Rider",
                            riderUser != null ? riderUser.getPhone() : "",
                            r.getVehicleType(),
                            r.getVehicleNumber(),
                            r.getStatus(),
                            r.isOnline(),
                            r.getCreatedAt());
                })
                .toList();

        return new ApprovalsOverview(vendorViews, riderViews);
    }

    @Transactional
    public VendorApprovalView updateVendorStatus(UUID vendorId, ApprovalStatus nextStatus) {
        Vendor vendor = vendorRepository.findById(vendorId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "VENDOR_NOT_FOUND", "Hotel not found"));
        vendor.setStatus(nextStatus);
        if (nextStatus == ApprovalStatus.SUSPENDED) {
            vendor.setOpen(false);
        }
        vendor = vendorRepository.save(vendor);
        menuCacheService.evictHotelMenu(vendor.getId());
        User owner = userRepository.findById(vendor.getOwnerUserId()).orElse(null);
        return new VendorApprovalView(
                vendor.getId(),
                vendor.getName(),
                vendor.getPhone(),
                vendor.getAddressText(),
                vendor.getStatus(),
                vendor.isOpen(),
                owner != null ? owner.getName() : "Owner",
                vendor.getCreatedAt());
    }

    @Transactional
    public RiderApprovalView updateRiderStatus(UUID riderId, ApprovalStatus nextStatus) {
        DeliveryPartner partner = deliveryPartnerRepository.findById(riderId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "RIDER_NOT_FOUND", "Delivery partner not found"));
        partner.setStatus(nextStatus);
        if (nextStatus == ApprovalStatus.SUSPENDED) {
            partner.setOnline(false);
        }
        partner = deliveryPartnerRepository.save(partner);
        User riderUser = userRepository.findById(partner.getUserId()).orElse(null);
        return new RiderApprovalView(
                partner.getId(),
                partner.getUserId(),
                riderUser != null ? riderUser.getName() : "Rider",
                riderUser != null ? riderUser.getPhone() : "",
                partner.getVehicleType(),
                partner.getVehicleNumber(),
                partner.getStatus(),
                partner.isOnline(),
                partner.getCreatedAt());
    }
}
