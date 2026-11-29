package com.nearbite.menu;

import com.nearbite.auth.AuthenticatedUser;
import com.nearbite.common.error.ApiException;
import com.nearbite.common.storage.StoredImage;
import com.nearbite.vendor.HotelCatalogDtos;
import jakarta.validation.Valid;
import java.io.IOException;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/hotel/me")
@PreAuthorize("hasRole('HOTEL_OWNER')")
public class HotelOwnerController {

    private final HotelOwnerService hotelOwnerService;

    public HotelOwnerController(HotelOwnerService hotelOwnerService) {
        this.hotelOwnerService = hotelOwnerService;
    }

    @GetMapping
    public ResponseEntity<HotelOwnerDtos.HotelOwnerProfileView> getMyHotel(
            @AuthenticationPrincipal AuthenticatedUser principal) {
        return ResponseEntity.ok(hotelOwnerService.getMyHotel(principal.userId()));
    }

    @PutMapping
    public ResponseEntity<HotelOwnerDtos.HotelOwnerProfileView> updateMyHotel(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @Valid @RequestBody HotelOwnerDtos.UpdateHotelRequest request) {
        return ResponseEntity.ok(hotelOwnerService.updateMyHotel(principal.userId(), request));
    }

    @PatchMapping("/open")
    public ResponseEntity<HotelOwnerDtos.HotelOwnerProfileView> toggleOpen(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @RequestBody HotelOwnerDtos.ToggleOpenRequest request) {
        return ResponseEntity.ok(hotelOwnerService.toggleOpen(principal.userId(), request.isOpen()));
    }

    @PostMapping(value = "/images", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<StoredImage> uploadImage(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @RequestPart("file") MultipartFile file) {
        try {
            return ResponseEntity.ok(hotelOwnerService.uploadHotelImage(principal.userId(), file.getBytes()));
        } catch (IOException ex) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "IMAGE_READ_ERROR", "Unable to read uploaded image");
        }
    }

    @PostMapping("/categories")
    public ResponseEntity<HotelCatalogDtos.MenuCategoryWithItemsView> createCategory(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @Valid @RequestBody HotelOwnerDtos.CategoryRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(hotelOwnerService.createCategory(principal.userId(), request));
    }

    @PutMapping("/categories/{categoryId}")
    public ResponseEntity<HotelCatalogDtos.MenuCategoryWithItemsView> updateCategory(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable UUID categoryId,
            @Valid @RequestBody HotelOwnerDtos.CategoryRequest request) {
        return ResponseEntity.ok(hotelOwnerService.updateCategory(principal.userId(), categoryId, request));
    }

    @DeleteMapping("/categories/{categoryId}")
    public ResponseEntity<Void> deleteCategory(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable UUID categoryId) {
        hotelOwnerService.deleteCategory(principal.userId(), categoryId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/items")
    public ResponseEntity<HotelCatalogDtos.MenuItemView> createItem(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @Valid @RequestBody HotelOwnerDtos.MenuItemRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(hotelOwnerService.createMenuItem(principal.userId(), request));
    }

    @PutMapping("/items/{itemId}")
    public ResponseEntity<HotelCatalogDtos.MenuItemView> updateItem(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable UUID itemId,
            @Valid @RequestBody HotelOwnerDtos.MenuItemRequest request) {
        return ResponseEntity.ok(hotelOwnerService.updateMenuItem(principal.userId(), itemId, request));
    }

    @PatchMapping("/items/{itemId}/availability")
    public ResponseEntity<HotelCatalogDtos.MenuItemView> toggleAvailability(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable UUID itemId,
            @RequestBody HotelOwnerDtos.AvailabilityRequest request) {
        return ResponseEntity.ok(
                hotelOwnerService.toggleItemAvailability(principal.userId(), itemId, request.isAvailable()));
    }

    @DeleteMapping("/items/{itemId}")
    public ResponseEntity<Void> deleteItem(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable UUID itemId) {
        hotelOwnerService.deleteMenuItem(principal.userId(), itemId);
        return ResponseEntity.noContent().build();
    }
}
