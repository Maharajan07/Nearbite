package com.nearbite.menu;

import com.nearbite.vendor.ApprovalStatus;
import com.nearbite.vendor.HotelCatalogDtos;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;

public final class HotelOwnerDtos {

    private HotelOwnerDtos() {
    }

    public record HotelOwnerProfileView(
            UUID id,
            String name,
            String description,
            String phone,
            String addressText,
            double lat,
            double lng,
            String logoUrl,
            String logoBlurDataUrl,
            String coverUrl,
            String coverBlurDataUrl,
            boolean isOpen,
            ApprovalStatus status,
            int avgPrepMinutes,
            int minOrderAmountPaise,
            List<HotelCatalogDtos.MenuCategoryWithItemsView> categories
    ) {
    }

    public record UpdateHotelRequest(
            @NotBlank @Size(min = 2, max = 160) String name,
            @Size(max = 500) String description,
            @NotBlank @Size(min = 5, max = 400) String addressText,
            @NotBlank @Size(min = 8, max = 20) String phone,
            @Min(5) @Max(120) int avgPrepMinutes,
            @Min(0) @Max(1_000_000) int minOrderAmountPaise,
            @Size(max = 500) String logoUrl,
            @Size(max = 2000) String logoBlurDataUrl,
            @Size(max = 500) String coverUrl,
            @Size(max = 2000) String coverBlurDataUrl
    ) {
    }

    public record ToggleOpenRequest(boolean isOpen) {
    }

    public record CategoryRequest(
            @NotBlank @Size(min = 1, max = 120) String name,
            @Min(0) @Max(1000) int sortOrder
    ) {
    }

    public record MenuItemRequest(
            UUID categoryId,
            @NotBlank @Size(min = 1, max = 160) String name,
            @Size(max = 500) String description,
            @Min(0) @Max(1_000_000) int pricePaise,
            @Size(max = 500) String imageUrl,
            @Size(max = 500) String imageThumbUrl,
            @Size(max = 2000) String imageBlurDataUrl,
            boolean isVeg,
            boolean isAvailable,
            @Min(0) @Max(1000) int sortOrder
    ) {
    }

    public record AvailabilityRequest(boolean isAvailable) {
    }
}
