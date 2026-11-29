package com.nearbite.vendor;

import java.util.List;
import java.util.UUID;

public final class HotelCatalogDtos {

    private HotelCatalogDtos() {
    }

    public record HotelSummaryView(
            UUID id,
            String name,
            String description,
            String addressText,
            String logoUrl,
            String logoBlurDataUrl,
            String coverUrl,
            String coverBlurDataUrl,
            boolean isOpen,
            int avgPrepMinutes,
            int minOrderAmountPaise,
            double distanceKm,
            boolean pureVeg
    ) {
    }

    public record MenuItemView(
            UUID id,
            UUID categoryId,
            String name,
            String description,
            int pricePaise,
            String imageUrl,
            String imageThumbUrl,
            String imageBlurDataUrl,
            boolean isVeg,
            boolean isAvailable,
            int sortOrder
    ) {
    }

    public record MenuCategoryWithItemsView(
            UUID id,
            String name,
            int sortOrder,
            List<MenuItemView> items
    ) {
    }

    public record HotelDetailView(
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
            int avgPrepMinutes,
            int minOrderAmountPaise,
            double distanceKm,
            List<MenuCategoryWithItemsView> categories
    ) {
    }
}
