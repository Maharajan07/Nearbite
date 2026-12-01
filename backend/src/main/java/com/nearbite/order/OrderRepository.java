package com.nearbite.order;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface OrderRepository extends JpaRepository<Order, UUID> {
    Optional<Order> findByIdempotencyKey(String idempotencyKey);

    List<Order> findByCustomerIdOrderByPlacedAtDesc(UUID customerId);

    List<Order> findByVendorIdOrderByPlacedAtDesc(UUID vendorId);
}
