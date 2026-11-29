package com.nearbite.vendor;

import com.nearbite.common.model.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.util.UUID;

@Entity
@Table(name = "vendors")
public class Vendor extends BaseEntity {

    @Column(name = "owner_user_id", nullable = false)
    private UUID ownerUserId;

    @Enumerated(EnumType.STRING)
    @Column(name = "vendor_type", nullable = false, length = 24)
    private VendorType vendorType = VendorType.FOOD;

    @Column(name = "name", nullable = false, length = 160)
    private String name;

    @Column(name = "description")
    private String description;

    @Column(name = "phone", nullable = false, length = 20)
    private String phone;

    @Column(name = "lat", nullable = false)
    private double lat;

    @Column(name = "lng", nullable = false)
    private double lng;

    @Column(name = "address_text", nullable = false, length = 400)
    private String addressText;

    @Column(name = "logo_url", length = 500)
    private String logoUrl;

    @Column(name = "logo_blur_data_url")
    private String logoBlurDataUrl;

    @Column(name = "cover_url", length = 500)
    private String coverUrl;

    @Column(name = "cover_blur_data_url")
    private String coverBlurDataUrl;

    @Column(name = "is_open", nullable = false)
    private boolean isOpen = false;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 24)
    private ApprovalStatus status = ApprovalStatus.PENDING;

    @Column(name = "avg_prep_minutes", nullable = false)
    private int avgPrepMinutes = 20;

    @Column(name = "commission_percent", nullable = false)
    private int commissionPercent = 15;

    @Column(name = "min_order_amount", nullable = false)
    private int minOrderAmount = 0;

    public UUID getOwnerUserId() {
        return ownerUserId;
    }

    public void setOwnerUserId(UUID ownerUserId) {
        this.ownerUserId = ownerUserId;
    }

    public VendorType getVendorType() {
        return vendorType;
    }

    public void setVendorType(VendorType vendorType) {
        this.vendorType = vendorType;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public String getPhone() {
        return phone;
    }

    public void setPhone(String phone) {
        this.phone = phone;
    }

    public double getLat() {
        return lat;
    }

    public void setLat(double lat) {
        this.lat = lat;
    }

    public double getLng() {
        return lng;
    }

    public void setLng(double lng) {
        this.lng = lng;
    }

    public String getAddressText() {
        return addressText;
    }

    public void setAddressText(String addressText) {
        this.addressText = addressText;
    }

    public String getLogoUrl() {
        return logoUrl;
    }

    public void setLogoUrl(String logoUrl) {
        this.logoUrl = logoUrl;
    }

    public String getLogoBlurDataUrl() {
        return logoBlurDataUrl;
    }

    public void setLogoBlurDataUrl(String logoBlurDataUrl) {
        this.logoBlurDataUrl = logoBlurDataUrl;
    }

    public String getCoverUrl() {
        return coverUrl;
    }

    public void setCoverUrl(String coverUrl) {
        this.coverUrl = coverUrl;
    }

    public String getCoverBlurDataUrl() {
        return coverBlurDataUrl;
    }

    public void setCoverBlurDataUrl(String coverBlurDataUrl) {
        this.coverBlurDataUrl = coverBlurDataUrl;
    }

    public boolean isOpen() {
        return isOpen;
    }

    public void setOpen(boolean open) {
        isOpen = open;
    }

    public ApprovalStatus getStatus() {
        return status;
    }

    public void setStatus(ApprovalStatus status) {
        this.status = status;
    }

    public int getAvgPrepMinutes() {
        return avgPrepMinutes;
    }

    public void setAvgPrepMinutes(int avgPrepMinutes) {
        this.avgPrepMinutes = avgPrepMinutes;
    }

    public int getCommissionPercent() {
        return commissionPercent;
    }

    public void setCommissionPercent(int commissionPercent) {
        this.commissionPercent = commissionPercent;
    }

    public int getMinOrderAmount() {
        return minOrderAmount;
    }

    public void setMinOrderAmount(int minOrderAmount) {
        this.minOrderAmount = minOrderAmount;
    }
}
