package com.nearbite.notification;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AdminAlertRepository extends JpaRepository<AdminAlert, UUID> {

    Optional<AdminAlert> findByOrderIdAndAlertType(UUID orderId, AdminAlertType alertType);

    List<AdminAlert> findByAcknowledgedFalseOrderByCreatedAtDesc();

    List<AdminAlert> findAllByOrderByCreatedAtDesc();
}
