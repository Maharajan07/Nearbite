package com.nearbite.menu;

import com.nearbite.common.error.ApiException;
import com.nearbite.common.storage.FileStorage;
import com.nearbite.common.storage.StoredImage;
import com.nearbite.common.validation.TextSanitizer;
import com.nearbite.vendor.ApprovalStatus;
import com.nearbite.vendor.HotelCatalogDtos;
import com.nearbite.vendor.MenuCacheService;
import com.nearbite.vendor.Vendor;
import com.nearbite.vendor.VendorRepository;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class HotelOwnerService {

    private final VendorRepository vendorRepository;
    private final MenuCategoryRepository categoryRepository;
    private final MenuItemRepository itemRepository;
    private final MenuCacheService menuCacheService;
    private final FileStorage fileStorage;

    public HotelOwnerService(
            VendorRepository vendorRepository,
            MenuCategoryRepository categoryRepository,
            MenuItemRepository itemRepository,
            MenuCacheService menuCacheService,
            FileStorage fileStorage) {
        this.vendorRepository = vendorRepository;
        this.categoryRepository = categoryRepository;
        this.itemRepository = itemRepository;
        this.menuCacheService = menuCacheService;
        this.fileStorage = fileStorage;
    }

    @Transactional(readOnly = true)
    public HotelOwnerDtos.HotelOwnerProfileView getMyHotel(UUID ownerUserId) {
        Vendor vendor = requireOwnedVendor(ownerUserId);
        return buildOwnerView(vendor);
    }

    @Transactional
    public HotelOwnerDtos.HotelOwnerProfileView updateMyHotel(
            UUID ownerUserId,
            HotelOwnerDtos.UpdateHotelRequest req) {
        Vendor vendor = requireOwnedVendor(ownerUserId);
        vendor.setName(TextSanitizer.sanitizeRequired(req.name(), 2, 160, "Hotel name"));
        vendor.setDescription(TextSanitizer.sanitize(req.description(), 500));
        vendor.setAddressText(TextSanitizer.sanitizeRequired(req.addressText(), 5, 400, "Address"));
        vendor.setPhone(TextSanitizer.sanitizeRequired(req.phone(), 8, 20, "Phone"));
        vendor.setAvgPrepMinutes(req.avgPrepMinutes());
        vendor.setMinOrderAmount(req.minOrderAmountPaise());
        if (req.logoUrl() != null) {
            vendor.setLogoUrl(sanitizeMediaUrl(req.logoUrl()));
            vendor.setLogoBlurDataUrl(sanitizeBlurDataUrl(req.logoBlurDataUrl()));
        }
        if (req.coverUrl() != null) {
            vendor.setCoverUrl(sanitizeMediaUrl(req.coverUrl()));
            vendor.setCoverBlurDataUrl(sanitizeBlurDataUrl(req.coverBlurDataUrl()));
        }
        vendor = vendorRepository.saveAndFlush(vendor);
        menuCacheService.evictHotelMenu(vendor.getId());
        return buildOwnerView(vendor);
    }

    @Transactional
    public HotelOwnerDtos.HotelOwnerProfileView toggleOpen(UUID ownerUserId, boolean isOpen) {
        Vendor vendor = requireOwnedVendor(ownerUserId);
        if (isOpen && vendor.getStatus() != ApprovalStatus.APPROVED) {
            throw new ApiException(
                    HttpStatus.FORBIDDEN,
                    "VENDOR_NOT_APPROVED",
                    "Hotel must be approved by an admin before opening for orders");
        }
        vendor.setOpen(isOpen);
        vendor = vendorRepository.saveAndFlush(vendor);
        menuCacheService.evictHotelMenu(vendor.getId());
        return buildOwnerView(vendor);
    }

    public StoredImage uploadHotelImage(UUID ownerUserId, byte[] bytes) {
        requireOwnedVendor(ownerUserId);
        return fileStorage.storeImage(bytes);
    }

    @Transactional
    public HotelCatalogDtos.MenuCategoryWithItemsView createCategory(
            UUID ownerUserId,
            HotelOwnerDtos.CategoryRequest req) {
        Vendor vendor = requireOwnedVendor(ownerUserId);
        MenuCategory category = new MenuCategory();
        category.setVendorId(vendor.getId());
        category.setName(TextSanitizer.sanitizeRequired(req.name(), 1, 120, "Category name"));
        category.setSortOrder(req.sortOrder());
        category = categoryRepository.saveAndFlush(category);
        menuCacheService.evictHotelMenu(vendor.getId());
        return new HotelCatalogDtos.MenuCategoryWithItemsView(category.getId(), category.getName(), category.getSortOrder(), List.of());
    }

    @Transactional
    public HotelCatalogDtos.MenuCategoryWithItemsView updateCategory(
            UUID ownerUserId,
            UUID categoryId,
            HotelOwnerDtos.CategoryRequest req) {
        Vendor vendor = requireOwnedVendor(ownerUserId);
        MenuCategory category = categoryRepository.findById(categoryId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "CATEGORY_NOT_FOUND", "Category not found"));
        if (!category.getVendorId().equals(vendor.getId())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "OWNERSHIP_VIOLATION", "You do not own this category");
        }
        category.setName(TextSanitizer.sanitizeRequired(req.name(), 1, 120, "Category name"));
        category.setSortOrder(req.sortOrder());
        category = categoryRepository.saveAndFlush(category);
        menuCacheService.evictHotelMenu(vendor.getId());
        return new HotelCatalogDtos.MenuCategoryWithItemsView(category.getId(), category.getName(), category.getSortOrder(), List.of());
    }

    @Transactional
    public void deleteCategory(UUID ownerUserId, UUID categoryId) {
        Vendor vendor = requireOwnedVendor(ownerUserId);
        MenuCategory category = categoryRepository.findById(categoryId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "CATEGORY_NOT_FOUND", "Category not found"));
        if (!category.getVendorId().equals(vendor.getId())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "OWNERSHIP_VIOLATION", "You do not own this category");
        }
        categoryRepository.delete(category);
        menuCacheService.evictHotelMenu(vendor.getId());
    }

    @Transactional
    public HotelCatalogDtos.MenuItemView createMenuItem(UUID ownerUserId, HotelOwnerDtos.MenuItemRequest req) {
        Vendor vendor = requireOwnedVendor(ownerUserId);
        UUID categoryId = validateOwnedCategory(vendor.getId(), req.categoryId());

        MenuItem item = new MenuItem();
        item.setVendorId(vendor.getId());
        applyItemFields(item, categoryId, req);
        item = itemRepository.saveAndFlush(item);
        menuCacheService.evictHotelMenu(vendor.getId());
        return toItemView(item);
    }

    @Transactional
    public HotelCatalogDtos.MenuItemView updateMenuItem(
            UUID ownerUserId,
            UUID itemId,
            HotelOwnerDtos.MenuItemRequest req) {
        Vendor vendor = requireOwnedVendor(ownerUserId);
        MenuItem item = requireOwnedItem(vendor.getId(), itemId);
        UUID categoryId = validateOwnedCategory(vendor.getId(), req.categoryId());

        applyItemFields(item, categoryId, req);
        item = itemRepository.saveAndFlush(item);
        menuCacheService.evictHotelMenu(vendor.getId());
        return toItemView(item);
    }

    @Transactional
    public HotelCatalogDtos.MenuItemView toggleItemAvailability(
            UUID ownerUserId,
            UUID itemId,
            boolean isAvailable) {
        Vendor vendor = requireOwnedVendor(ownerUserId);
        MenuItem item = requireOwnedItem(vendor.getId(), itemId);
        item.setAvailable(isAvailable);
        item = itemRepository.saveAndFlush(item);
        menuCacheService.evictHotelMenu(vendor.getId());
        return toItemView(item);
    }

    @Transactional
    public void deleteMenuItem(UUID ownerUserId, UUID itemId) {
        Vendor vendor = requireOwnedVendor(ownerUserId);
        MenuItem item = requireOwnedItem(vendor.getId(), itemId);
        itemRepository.delete(item);
        menuCacheService.evictHotelMenu(vendor.getId());
    }

    private Vendor requireOwnedVendor(UUID ownerUserId) {
        return vendorRepository.findFirstByOwnerUserId(ownerUserId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "VENDOR_NOT_FOUND", "Hotel profile not found"));
    }

    private MenuItem requireOwnedItem(UUID vendorId, UUID itemId) {
        MenuItem item = itemRepository.findById(itemId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "MENU_ITEM_NOT_FOUND", "Menu item not found"));
        if (!item.getVendorId().equals(vendorId)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "OWNERSHIP_VIOLATION", "You do not own this menu item");
        }
        return item;
    }

    private UUID validateOwnedCategory(UUID vendorId, UUID categoryId) {
        if (categoryId == null) {
            return null;
        }
        MenuCategory category = categoryRepository.findById(categoryId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "CATEGORY_NOT_FOUND", "Category not found"));
        if (!category.getVendorId().equals(vendorId)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "OWNERSHIP_VIOLATION", "Category belongs to another hotel");
        }
        return categoryId;
    }

    private void applyItemFields(MenuItem item, UUID categoryId, HotelOwnerDtos.MenuItemRequest req) {
        item.setCategoryId(categoryId);
        item.setName(TextSanitizer.sanitizeRequired(req.name(), 1, 160, "Item name"));
        item.setDescription(TextSanitizer.sanitize(req.description(), 500));
        item.setPricePaise(req.pricePaise());
        item.setVeg(req.isVeg());
        item.setAvailable(req.isAvailable());
        item.setSortOrder(req.sortOrder());
        if (req.imageUrl() != null) {
            item.setImageUrl(sanitizeMediaUrl(req.imageUrl()));
            item.setImageThumbUrl(sanitizeMediaUrl(req.imageThumbUrl()));
            item.setImageBlurDataUrl(sanitizeBlurDataUrl(req.imageBlurDataUrl()));
        }
    }

    private String sanitizeMediaUrl(String url) {
        if (url == null || url.isBlank()) {
            return null;
        }
        String trimmed = url.trim();
        if (!trimmed.startsWith("/api/v1/media/") && !trimmed.startsWith("https://")) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_MEDIA_URL", "Invalid image URL");
        }
        return trimmed;
    }

    private String sanitizeBlurDataUrl(String dataUrl) {
        if (dataUrl == null || dataUrl.isBlank()) {
            return null;
        }
        String trimmed = dataUrl.trim();
        if (!trimmed.startsWith("data:image/webp;base64,")) {
            return null;
        }
        return trimmed;
    }

    private HotelOwnerDtos.HotelOwnerProfileView buildOwnerView(Vendor vendor) {
        List<MenuCategory> categories = categoryRepository.findByVendorIdOrderBySortOrderAscCreatedAtAsc(vendor.getId());
        List<MenuItem> items = itemRepository.findByVendorIdOrderBySortOrderAscCreatedAtAsc(vendor.getId());

        Map<UUID, List<HotelCatalogDtos.MenuItemView>> itemsByCategory = new LinkedHashMap<>();
        for (MenuCategory cat : categories) {
            itemsByCategory.put(cat.getId(), new ArrayList<>());
        }
        List<HotelCatalogDtos.MenuItemView> uncategorized = new ArrayList<>();

        for (MenuItem item : items) {
            HotelCatalogDtos.MenuItemView view = toItemView(item);
            if (item.getCategoryId() != null && itemsByCategory.containsKey(item.getCategoryId())) {
                itemsByCategory.get(item.getCategoryId()).add(view);
            } else {
                uncategorized.add(view);
            }
        }

        List<HotelCatalogDtos.MenuCategoryWithItemsView> catViews = new ArrayList<>();
        for (MenuCategory cat : categories) {
            catViews.add(new HotelCatalogDtos.MenuCategoryWithItemsView(
                    cat.getId(), cat.getName(), cat.getSortOrder(), itemsByCategory.get(cat.getId())));
        }
        if (!uncategorized.isEmpty()) {
            catViews.add(new HotelCatalogDtos.MenuCategoryWithItemsView(null, "Uncategorized", 999, uncategorized));
        }

        return new HotelOwnerDtos.HotelOwnerProfileView(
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
                vendor.getStatus(),
                vendor.getAvgPrepMinutes(),
                vendor.getMinOrderAmount(),
                catViews);
    }

    private HotelCatalogDtos.MenuItemView toItemView(MenuItem item) {
        return new HotelCatalogDtos.MenuItemView(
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
    }
}
