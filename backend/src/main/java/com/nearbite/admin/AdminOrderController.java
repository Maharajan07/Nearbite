package com.nearbite.admin;

import com.nearbite.auth.AuthenticatedUser;
import com.nearbite.notification.AdminAlert;
import com.nearbite.order.OrderDtos;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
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
@RequestMapping("/api/v1/admin")
@PreAuthorize("hasRole('ADMIN')")
public class AdminOrderController {

    public record AssignRiderRequest(@NotNull UUID partnerId) {
    }

    public record AdminCancelRequest(@Size(max = 500) String reason) {
    }

    private final AdminOrderService adminOrderService;

    public AdminOrderController(AdminOrderService adminOrderService) {
        this.adminOrderService = adminOrderService;
    }

    @GetMapping("/orders")
    public ResponseEntity<List<OrderDtos.OrderResponse>> listAllOrders() {
        return ResponseEntity.ok(adminOrderService.listAllOrders());
    }

    @GetMapping("/alerts")
    public ResponseEntity<List<AdminAlert>> listAlerts() {
        return ResponseEntity.ok(adminOrderService.listAlerts());
    }

    @PostMapping("/alerts/{alertId}/ack")
    public ResponseEntity<AdminAlert> acknowledgeAlert(@PathVariable UUID alertId) {
        return ResponseEntity.ok(adminOrderService.acknowledgeAlert(alertId));
    }

    @GetMapping("/riders/approved")
    public ResponseEntity<List<AdminOrderService.ApprovedRiderSummary>> listApprovedRiders() {
        return ResponseEntity.ok(adminOrderService.listApprovedRiders());
    }

    @PostMapping("/orders/{orderId}/assign-rider")
    public ResponseEntity<OrderDtos.OrderResponse> assignRider(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable UUID orderId,
            @Valid @RequestBody AssignRiderRequest request) {
        return ResponseEntity.ok(adminOrderService.assignOrReassignRider(
                principal.userId(), orderId, request.partnerId()));
    }

    @PostMapping("/orders/{orderId}/cancel")
    public ResponseEntity<OrderDtos.OrderResponse> cancelOrder(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable UUID orderId,
            @Valid @RequestBody(required = false) AdminCancelRequest request) {
        String reason = request != null ? request.reason() : null;
        return ResponseEntity.ok(adminOrderService.forceCancelOrder(principal.userId(), orderId, reason));
    }
}
