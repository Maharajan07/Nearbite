package com.nearbite.delivery;

import com.nearbite.vendor.ApprovalStatus;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DeliveryPartnerRepository extends JpaRepository<DeliveryPartner, UUID> {
    Optional<DeliveryPartner> findByUserId(UUID userId);

    List<DeliveryPartner> findByStatusOrderByCreatedAtDesc(ApprovalStatus status);

    List<DeliveryPartner> findByStatusAndIsOnlineTrue(ApprovalStatus status);

    List<DeliveryPartner> findAllByOrderByCreatedAtDesc();
}
