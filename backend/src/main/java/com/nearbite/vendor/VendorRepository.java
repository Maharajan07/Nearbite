package com.nearbite.vendor;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface VendorRepository extends JpaRepository<Vendor, UUID> {
    Optional<Vendor> findFirstByOwnerUserId(UUID ownerUserId);

    List<Vendor> findByStatusOrderByCreatedAtDesc(ApprovalStatus status);

    List<Vendor> findAllByOrderByCreatedAtDesc();

    List<Vendor> findByVendorTypeAndStatusAndIsOpenTrue(VendorType vendorType, ApprovalStatus status);

    Optional<Vendor> findByIdAndVendorTypeAndStatusAndIsOpenTrue(UUID id, VendorType vendorType, ApprovalStatus status);
}
