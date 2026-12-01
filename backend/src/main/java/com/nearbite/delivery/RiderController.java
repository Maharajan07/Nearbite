package com.nearbite.delivery;

import com.nearbite.auth.AuthenticatedUser;
import com.nearbite.order.OrderDtos;
import jakarta.validation.Valid;
import java.security.Principal;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/rider")
@PreAuthorize("hasRole('DELIVERY_PARTNER')")
public class RiderController {

    public record StompLocationBatchPayload(
            UUID orderId,
            List<DeliveryDtos.LocationPointRequest> points
    ) {
    }

    private final DeliveryService deliveryService;
    private final RiderLocationService locationService;

    public RiderController(
            DeliveryService deliveryService,
            RiderLocationService locationService) {
        this.deliveryService = deliveryService;
        this.locationService = locationService;
    }

    @GetMapping("/me")
    public ResponseEntity<DeliveryDtos.RiderProfileView> getProfile(
            @AuthenticationPrincipal AuthenticatedUser principal) {
        return ResponseEntity.ok(deliveryService.getRiderProfile(principal.userId()));
    }

    @PatchMapping("/me/online")
    public ResponseEntity<DeliveryDtos.RiderProfileView> toggleOnline(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @Valid @RequestBody DeliveryDtos.ToggleOnlineRequest request) {
        return ResponseEntity.ok(deliveryService.toggleOnline(principal.userId(), request));
    }

    @GetMapping("/offers")
    public ResponseEntity<List<DeliveryDtos.RiderOfferView>> listOffers(
            @AuthenticationPrincipal AuthenticatedUser principal) {
        return ResponseEntity.ok(deliveryService.listNearbyOffers(principal.userId()));
    }

    @PostMapping("/offers/{orderId}/accept")
    public ResponseEntity<DeliveryDtos.RiderDeliveryView> acceptOffer(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable UUID orderId) {
        return ResponseEntity.ok(deliveryService.acceptOffer(principal.userId(), orderId));
    }

    @PostMapping("/deliveries/{orderId}/pickup")
    public ResponseEntity<DeliveryDtos.RiderDeliveryView> markPickedUp(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable UUID orderId) {
        return ResponseEntity.ok(deliveryService.markPickedUp(principal.userId(), orderId));
    }

    @PostMapping("/deliveries/{orderId}/deliver")
    public ResponseEntity<DeliveryDtos.RiderDeliveryView> markDelivered(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable UUID orderId,
            @Valid @RequestBody DeliveryDtos.VerifyDeliveryCodeRequest request) {
        return ResponseEntity.ok(deliveryService.markDelivered(principal.userId(), orderId, request.deliveryCode()));
    }

    @PostMapping("/deliveries/{orderId}/location")
    public ResponseEntity<OrderDtos.RiderLocationView> uploadLocationBatch(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable UUID orderId,
            @Valid @RequestBody DeliveryDtos.BatchLocationRequest request) {
        return ResponseEntity.ok(locationService.recordLocationBatch(principal.userId(), orderId, request.points()));
    }

    @MessageMapping("/rider/location")
    public void handleStompLocation(StompLocationBatchPayload payload, Principal rawPrincipal) {
        if (payload == null || payload.orderId() == null || payload.points() == null) {
            return;
        }
        if (rawPrincipal instanceof UsernamePasswordAuthenticationToken auth
                && auth.getPrincipal() instanceof AuthenticatedUser user) {
            locationService.recordLocationBatch(user.userId(), payload.orderId(), payload.points());
        }
    }
}
