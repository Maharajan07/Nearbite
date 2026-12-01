package com.nearbite.menu;

import com.nearbite.auth.AuthenticatedUser;
import com.nearbite.order.OrderDtos;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/hotel/me/orders")
@PreAuthorize("hasRole('HOTEL_OWNER')")
public class HotelOrderController {

    public record RejectOrderRequest(
            @NotBlank @Size(min = 3, max = 500) String reason
    ) {
    }

    private final HotelOrderService hotelOrderService;

    public HotelOrderController(HotelOrderService hotelOrderService) {
        this.hotelOrderService = hotelOrderService;
    }

    @GetMapping
    public ResponseEntity<List<OrderDtos.OrderResponse>> listOrders(
            @AuthenticationPrincipal AuthenticatedUser principal) {
        return ResponseEntity.ok(hotelOrderService.listHotelOrders(principal.userId()));
    }

    @PostMapping("/{orderId}/accept")
    public ResponseEntity<OrderDtos.OrderResponse> acceptOrder(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable UUID orderId) {
        return ResponseEntity.ok(hotelOrderService.acceptOrder(principal.userId(), orderId));
    }

    @PostMapping("/{orderId}/reject")
    public ResponseEntity<OrderDtos.OrderResponse> rejectOrder(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable UUID orderId,
            @Valid @RequestBody RejectOrderRequest request) {
        return ResponseEntity.ok(hotelOrderService.rejectOrder(principal.userId(), orderId, request.reason()));
    }

    @PostMapping("/{orderId}/preparing")
    public ResponseEntity<OrderDtos.OrderResponse> markPreparing(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable UUID orderId) {
        return ResponseEntity.ok(hotelOrderService.markPreparing(principal.userId(), orderId));
    }

    @PostMapping("/{orderId}/ready")
    public ResponseEntity<OrderDtos.OrderResponse> markReady(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable UUID orderId) {
        return ResponseEntity.ok(hotelOrderService.markReady(principal.userId(), orderId));
    }
}
