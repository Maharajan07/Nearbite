package com.nearbite.order;

import com.nearbite.common.model.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "orders")
public class Order extends BaseEntity {

    @Column(name = "order_number", nullable = false, unique = true, length = 32)
    private String orderNumber;

    @Column(name = "customer_id", nullable = false)
    private UUID customerId;

    @Column(name = "vendor_id", nullable = false)
    private UUID vendorId;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "delivery_address_snapshot", nullable = false, columnDefinition = "jsonb")
    private DeliveryAddressSnapshot deliveryAddressSnapshot;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 24)
    private OrderStatus status;

    @Enumerated(EnumType.STRING)
    @Column(name = "payment_method", nullable = false, length = 24)
    private PaymentMethod paymentMethod;

    @Enumerated(EnumType.STRING)
    @Column(name = "payment_status", nullable = false, length = 24)
    private PaymentStatus paymentStatus;

    @Column(name = "subtotal_paise", nullable = false)
    private int subtotalPaise;

    @Column(name = "delivery_fee_paise", nullable = false)
    private int deliveryFeePaise;

    @Column(name = "total_paise", nullable = false)
    private int totalPaise;

    @Column(name = "delivery_code", nullable = false, length = 8)
    private String deliveryCode;

    @Column(name = "idempotency_key", nullable = false, unique = true, length = 128)
    private String idempotencyKey;

    @Column(name = "placed_at", nullable = false)
    private Instant placedAt;

    @Column(name = "accepted_at")
    private Instant acceptedAt;

    @Column(name = "ready_at")
    private Instant readyAt;

    @Column(name = "picked_up_at")
    private Instant pickedUpAt;

    @Column(name = "delivered_at")
    private Instant deliveredAt;

    @Column(name = "cancelled_reason", length = 500)
    private String cancelledReason;

    @Column(name = "cancelled_by")
    private UUID cancelledBy;

    @Column(name = "accept_alert_sent_at")
    private Instant acceptAlertSentAt;

    @Column(name = "ready_alert_sent_at")
    private Instant readyAlertSentAt;

    @Column(name = "delivery_code_attempts", nullable = false)
    private int deliveryCodeAttempts = 0;

    @Column(name = "delivery_code_locked", nullable = false)
    private boolean deliveryCodeLocked = false;

    public String getOrderNumber() {
        return orderNumber;
    }

    public void setOrderNumber(String orderNumber) {
        this.orderNumber = orderNumber;
    }

    public UUID getCustomerId() {
        return customerId;
    }

    public void setCustomerId(UUID customerId) {
        this.customerId = customerId;
    }

    public UUID getVendorId() {
        return vendorId;
    }

    public void setVendorId(UUID vendorId) {
        this.vendorId = vendorId;
    }

    public DeliveryAddressSnapshot getDeliveryAddressSnapshot() {
        return deliveryAddressSnapshot;
    }

    public void setDeliveryAddressSnapshot(DeliveryAddressSnapshot deliveryAddressSnapshot) {
        this.deliveryAddressSnapshot = deliveryAddressSnapshot;
    }

    public OrderStatus getStatus() {
        return status;
    }

    public void setStatus(OrderStatus status) {
        this.status = status;
    }

    public PaymentMethod getPaymentMethod() {
        return paymentMethod;
    }

    public void setPaymentMethod(PaymentMethod paymentMethod) {
        this.paymentMethod = paymentMethod;
    }

    public PaymentStatus getPaymentStatus() {
        return paymentStatus;
    }

    public void setPaymentStatus(PaymentStatus paymentStatus) {
        this.paymentStatus = paymentStatus;
    }

    public int getSubtotalPaise() {
        return subtotalPaise;
    }

    public void setSubtotalPaise(int subtotalPaise) {
        this.subtotalPaise = subtotalPaise;
    }

    public int getDeliveryFeePaise() {
        return deliveryFeePaise;
    }

    public void setDeliveryFeePaise(int deliveryFeePaise) {
        this.deliveryFeePaise = deliveryFeePaise;
    }

    public int getTotalPaise() {
        return totalPaise;
    }

    public void setTotalPaise(int totalPaise) {
        this.totalPaise = totalPaise;
    }

    public String getDeliveryCode() {
        return deliveryCode;
    }

    public void setDeliveryCode(String deliveryCode) {
        this.deliveryCode = deliveryCode;
    }

    public String getIdempotencyKey() {
        return idempotencyKey;
    }

    public void setIdempotencyKey(String idempotencyKey) {
        this.idempotencyKey = idempotencyKey;
    }

    public Instant getPlacedAt() {
        return placedAt;
    }

    public void setPlacedAt(Instant placedAt) {
        this.placedAt = placedAt;
    }

    public Instant getAcceptedAt() {
        return acceptedAt;
    }

    public void setAcceptedAt(Instant acceptedAt) {
        this.acceptedAt = acceptedAt;
    }

    public Instant getReadyAt() {
        return readyAt;
    }

    public void setReadyAt(Instant readyAt) {
        this.readyAt = readyAt;
    }

    public Instant getPickedUpAt() {
        return pickedUpAt;
    }

    public void setPickedUpAt(Instant pickedUpAt) {
        this.pickedUpAt = pickedUpAt;
    }

    public Instant getDeliveredAt() {
        return deliveredAt;
    }

    public void setDeliveredAt(Instant deliveredAt) {
        this.deliveredAt = deliveredAt;
    }

    public String getCancelledReason() {
        return cancelledReason;
    }

    public void setCancelledReason(String cancelledReason) {
        this.cancelledReason = cancelledReason;
    }

    public UUID getCancelledBy() {
        return cancelledBy;
    }

    public void setCancelledBy(UUID cancelledBy) {
        this.cancelledBy = cancelledBy;
    }

    public Instant getAcceptAlertSentAt() {
        return acceptAlertSentAt;
    }

    public void setAcceptAlertSentAt(Instant acceptAlertSentAt) {
        this.acceptAlertSentAt = acceptAlertSentAt;
    }

    public Instant getReadyAlertSentAt() {
        return readyAlertSentAt;
    }

    public void setReadyAlertSentAt(Instant readyAlertSentAt) {
        this.readyAlertSentAt = readyAlertSentAt;
    }

    public int getDeliveryCodeAttempts() {
        return deliveryCodeAttempts;
    }

    public void setDeliveryCodeAttempts(int deliveryCodeAttempts) {
        this.deliveryCodeAttempts = deliveryCodeAttempts;
    }

    public boolean isDeliveryCodeLocked() {
        return deliveryCodeLocked;
    }

    public void setDeliveryCodeLocked(boolean deliveryCodeLocked) {
        this.deliveryCodeLocked = deliveryCodeLocked;
    }
}
