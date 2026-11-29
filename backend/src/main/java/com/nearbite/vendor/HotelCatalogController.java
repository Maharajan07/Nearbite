package com.nearbite.vendor;

import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/hotels")
public class HotelCatalogController {

    private final HotelCatalogService catalogService;

    public HotelCatalogController(HotelCatalogService catalogService) {
        this.catalogService = catalogService;
    }

    @GetMapping
    public ResponseEntity<List<HotelCatalogDtos.HotelSummaryView>> listHotels(
            @RequestParam(required = false) Double lat,
            @RequestParam(required = false) Double lng,
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "false") boolean vegOnly) {
        return ResponseEntity.ok(catalogService.listNearbyOpenHotels(lat, lng, search, vegOnly));
    }

    @GetMapping("/{id}")
    public ResponseEntity<HotelCatalogDtos.HotelDetailView> getHotel(
            @PathVariable UUID id,
            @RequestParam(required = false) Double lat,
            @RequestParam(required = false) Double lng) {
        return ResponseEntity.ok(catalogService.getOpenHotelDetail(id, lat, lng));
    }
}
