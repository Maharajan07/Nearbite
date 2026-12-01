package com.nearbite.order;

import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface OrderRepository extends JpaRepository<Order, UUID> {
    Optional<Order> findByIdempotencyKey(String idempotencyKey);

    List<Order> findByCustomerIdOrderByPlacedAtDesc(UUID customerId);

    List<Order> findByVendorIdOrderByPlacedAtDesc(UUID vendorId);

    List<Order> findAllByOrderByPlacedAtDesc();

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT o FROM Order o WHERE o.id = :id")
    Optional<Order> findByIdForUpdate(@Param("id") UUID id);

    @Query("""
            SELECT o FROM Order o
            WHERE o.status = :status
              AND o.placedAt <= :cutoff
              AND o.acceptAlertSentAt IS NULL
            """)
    List<Order> findUnacceptedForAlert(@Param("status") OrderStatus status, @Param("cutoff") Instant cutoff);

    @Query("""
            SELECT o FROM Order o
            WHERE o.status = :status
              AND o.placedAt <= :cutoff
            """)
    List<Order> findUnacceptedForCancel(@Param("status") OrderStatus status, @Param("cutoff") Instant cutoff);

    @Query("""
            SELECT o FROM Order o
            WHERE o.status = :status
              AND o.readyAt IS NOT NULL
              AND o.readyAt <= :cutoff
              AND o.readyAlertSentAt IS NULL
            """)
    List<Order> findReadyWithoutRiderForAlert(@Param("status") OrderStatus status, @Param("cutoff") Instant cutoff);
}
