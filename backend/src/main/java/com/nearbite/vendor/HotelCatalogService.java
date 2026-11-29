package com.nearbite.vendor;

import com.nearbite.common.distance.DistanceService;
import com.nearbite.common.error.ApiException;
import com.nearbite.common.settings.AppSetting;
import com.nearbite.common.settings.AppSettingRepository;
import com.nearbite.menu.MenuCategory;
import com.nearbite.menu.MenuCategoryRepository;
import com.nearbite.menu.MenuItem;
import com.nearbite.menu.MenuItemRepository;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class HotelCatalogService {

    private static final double DEFAULT_RADIUS_KM = 7.0;

    private final VendorRepository vendorRepository;
    private final MenuCategoryRepository categoryRepository;
    private final MenuItemRepository itemRepository;
    private final AppSettingRepository settingRepository;
    private final DistanceService distanceService;
    private final MenuCacheService menuCacheService;
    private final double defaultLat;
    private final double defaultLng;

    public HotelCatalogService(
            VendorRepository vendorRepository,
            MenuCategoryRepository categoryRepository,
            MenuItemRepository itemRepository,
            AppSettingRepository settingRepository,
            DistanceService distanceService,
            MenuCacheService menuCacheService,
            @Value("${nearbite.seed.center-lat:13.0418}") double defaultLat,
            @Value("${nearbite.seed.center-lng:80.2341}") double defaultLng) {
        this.vendorRepository = vendorRepository;
        this.categoryRepository = categoryRepository;
        this.itemRepository = itemRepository;
        this.settingRepository = settingRepository;
        this.distanceService = distanceService;
        this.menuCacheService = menuCacheService;
        this.defaultLat = defaultLat;
        this.defaultLng = defaultLng;
    }

    @Transactional(readOnly = true)
    public List<HotelCatalogDtos.HotelSummaryView> listNearbyOpenHotels(
            Double lat,
            Double lng,
            String search,
            boolean vegOnly) {
        double originLat = lat != null ? lat : defaultLat;
        double originLng = lng != null ? lng : defaultLng;
        double radiusKm = resolveDeliveryRadiusKm();
        String query = search == null ? "" : search.trim().toLowerCase(Locale.ROOT);

        List<Vendor> openApproved = vendorRepository.findByVendorTypeAndStatusAndIsOpenTrue(
                VendorType.FOOD, ApprovalStatus.APPROVED);

        List<HotelCatalogDtos.HotelSummaryView> results = new ArrayList<>();
        for (Vendor vendor : openApproved) {
            double dist = roundOneDecimal(distanceService.distanceKm(originLat, originLng, vendor.getLat(), vendor.getLng()));
            if (dist > radiusKm) {
                continue;
            }

            List<MenuItem> items = itemRepository.findByVendorIdOrderBySortOrderAscCreatedAtAsc(vendor.getId());
            boolean pureVeg = !items.isEmpty() && items.stream().allMatch(MenuItem::isVeg);
            if (vegOnly && !pureVeg) {
                continue;
            }

            if (!query.isEmpty() && !matchesQuery(vendor, items, query)) {
                continue;
            }

            results.add(new HotelCatalogDtos.HotelSummaryView(
                    vendor.getId(),
                    vendor.getName(),
                    vendor.getDescription(),
                    vendor.getAddressText(),
                    vendor.getLogoUrl(),
                    vendor.getLogoBlurDataUrl(),
                    vendor.getCoverUrl(),
                    vendor.getCoverBlurDataUrl(),
                    vendor.isOpen(),
                    vendor.getAvgPrepMinutes(),
                    vendor.getMinOrderAmount(),
                    dist,
                    pureVeg));
        }

        results.sort(Comparator.comparingDouble(HotelCatalogDtos.HotelSummaryView::distanceKm)
                .thenComparing(HotelCatalogDtos.HotelSummaryView::name));
        return results;
    }

    @Transactional(readOnly = true)
    public HotelCatalogDtos.HotelDetailView getOpenHotelDetail(UUID vendorId, Double lat, Double lng) {
        double originLat = lat != null ? lat : defaultLat;
        double originLng = lng != null ? lng : defaultLng;

        Vendor vendor = vendorRepository.findByIdAndVendorTypeAndStatusAndIsOpenTrue(
                        vendorId, VendorType.FOOD, ApprovalStatus.APPROVED)
                .orElseThrow(() -> new ApiException(
                        HttpStatus.NOT_FOUND,
                        "HOTEL_NOT_FOUND",
                        "Hotel not found or currently closed"));

        double dist = roundOneDecimal(distanceService.distanceKm(originLat, originLng, vendor.getLat(), vendor.getLng()));

        var cached = menuCacheService.getHotelMenu(vendorId, HotelCatalogDtos.HotelDetailView.class);
        if (cached.isPresent()) {
            HotelCatalogDtos.HotelDetailView view = cached.get();
            return new HotelCatalogDtos.HotelDetailView(
                    view.id(), view.name(), view.description(), view.phone(), view.addressText(),
                    view.lat(), view.lng(), view.logoUrl(), view.logoBlurDataUrl(),
                    view.coverUrl(), view.coverBlurDataUrl(), view.isOpen(),
                    view.avgPrepMinutes(), view.minOrderAmountPaise(), dist, view.categories());
        }

        List<MenuCategory> categories = categoryRepository.findByVendorIdOrderBySortOrderAscCreatedAtAsc(vendorId);
        List<MenuItem> items = itemRepository.findByVendorIdOrderBySortOrderAscCreatedAtAsc(vendorId);

        Map<UUID, List<HotelCatalogDtos.MenuItemView>> itemsByCategory = new LinkedHashMap<>();
        for (MenuCategory cat : categories) {
            itemsByCategory.put(cat.getId(), new ArrayList<>());
        }
        List<HotelCatalogDtos.MenuItemView> uncategorized = new ArrayList<>();

        for (MenuItem item : items) {
            HotelCatalogDtos.MenuItemView view = new HotelCatalogDtos.MenuItemView(
                    item.getId(),
                    item.getCategoryId(),
                    item.getName(),
                    item.getDescription(),
                    item.getPricePaise(),
                    item.getImageUrl(),
                    item.getImageThumbUrl(),
                    item.getImageBlurDataUrl(),
                    item.isVeg(),
                    item.isAvailable(),
                    item.getSortOrder());
            if (item.getCategoryId() != null && itemsByCategory.containsKey(item.getCategoryId())) {
                itemsByCategory.get(item.getCategoryId()).add(view);
            } else {
                uncategorized.add(view);
            }
        }

        List<HotelCatalogDtos.MenuCategoryWithItemsView> categoryViews = new ArrayList<>();
        for (MenuCategory cat : categories) {
            categoryViews.add(new HotelCatalogDtos.MenuCategoryWithItemsView(
                    cat.getId(),
                    cat.getName(),
                    cat.getSortOrder(),
                    itemsByCategory.get(cat.getId())));
        }
        if (!uncategorized.isEmpty()) {
            categoryViews.add(new HotelCatalogDtos.MenuCategoryWithItemsView(
                    null, "Menu", 999, uncategorized));
        }

        HotelCatalogDtos.HotelDetailView detail = new HotelCatalogDtos.HotelDetailView(
                vendor.getId(),
                vendor.getName(),
                vendor.getDescription(),
                vendor.getPhone(),
                vendor.getAddressText(),
                vendor.getLat(),
                vendor.getLng(),
                vendor.getLogoUrl(),
                vendor.getLogoBlurDataUrl(),
                vendor.getCoverUrl(),
                vendor.getCoverBlurDataUrl(),
                vendor.isOpen(),
                vendor.getAvgPrepMinutes(),
                vendor.getMinOrderAmount(),
                dist,
                categoryViews);

        menuCacheService.putHotelMenu(vendorId, detail);
        return detail;
    }

    private boolean matchesQuery(Vendor vendor, List<MenuItem> items, String query) {
        if (vendor.getName().toLowerCase(Locale.ROOT).contains(query)) {
            return true;
        }
        if (vendor.getDescription() != null && vendor.getDescription().toLowerCase(Locale.ROOT).contains(query)) {
            return true;
        }
        return items.stream().anyMatch(i -> i.getName().toLowerCase(Locale.ROOT).contains(query));
    }

    private double resolveDeliveryRadiusKm() {
        return settingRepository.findById("delivery_radius_km")
                .map(AppSetting::getValue)
                .map(val -> {
                    try {
                        return Double.parseDouble(val);
                    } catch (NumberFormatException ex) {
                        return DEFAULT_RADIUS_KM;
                    }
                })
                .orElse(DEFAULT_RADIUS_KM);
    }

    private double roundOneDecimal(double value) {
        return Math.round(value * 10.0) / 10.0;
    }
}
