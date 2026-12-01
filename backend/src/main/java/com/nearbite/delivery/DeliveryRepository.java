package com.nearbite.delivery;

import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface DeliveryRepository extends JpaRepository<Delivery, UUID> {

    Optional<Delivery> findByOrderId(UUID orderId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT d FROM Delivery d WHERE d.orderId = :orderId")
    Optional<Delivery> findByOrderIdForUpdate(@Param("orderId") UUID orderId);

    List<Delivery> findByStatusOrderByCreatedAtAsc(DeliveryStatus status);

    List<Delivery> findByPartnerIdAndStatusInOrderByAssignedAtDesc(
            UUID partnerId, Collection<DeliveryStatus> statuses);

    boolean existsByPartnerIdAndStatusIn(UUID partnerId, Collection<DeliveryStatus> statuses);

    List<Delivery> findByPartnerIdAndStatusOrderByUpdatedAtDesc(UUID partnerId, DeliveryStatus status);

    List<Delivery> findByOrderIdIn(Collection<UUID> orderIds);
}
