package com.nearbite.notification;

import com.nearbite.common.model.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.util.UUID;

@Entity
@Table(name = "admin_alerts")
public class AdminAlert extends BaseEntity {

    @Enumerated(EnumType.STRING)
    @Column(name = "alert_type", nullable = false, length = 64)
    private AdminAlertType alertType;

    @Column(name = "order_id", nullable = false)
    private UUID orderId;

    @Column(name = "vendor_id")
    private UUID vendorId;

    @Column(name = "message", nullable = false, length = 500)
    private String message;

    @Column(name = "acknowledged", nullable = false)
    private boolean acknowledged = false;

    public AdminAlertType getAlertType() {
        return alertType;
    }

    public void setAlertType(AdminAlertType alertType) {
        this.alertType = alertType;
    }

    public UUID getOrderId() {
        return orderId;
    }

    public void setOrderId(UUID orderId) {
        this.orderId = orderId;
    }

    public UUID getVendorId() {
        return vendorId;
    }

    public void setVendorId(UUID vendorId) {
        this.vendorId = vendorId;
    }

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
    }

    public boolean isAcknowledged() {
        return acknowledged;
    }

    public void setAcknowledged(boolean acknowledged) {
        this.acknowledged = acknowledged;
    }
}
