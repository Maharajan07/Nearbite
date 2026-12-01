package com.nearbite.order;

import com.nearbite.auth.AuthenticatedUser;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/orders")
@PreAuthorize("hasRole('CUSTOMER')")
public class OrderController {

    private final OrderService orderService;

    public OrderController(OrderService orderService) {
        this.orderService = orderService;
    }

    @PostMapping("/quote")
    public ResponseEntity<OrderDtos.OrderQuoteResponse> quote(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @Valid @RequestBody OrderDtos.QuoteOrderRequest request) {
        return ResponseEntity.ok(orderService.quoteOrder(principal.userId(), request));
    }

    @PostMapping
    public ResponseEntity<OrderDtos.OrderResponse> placeOrder(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody OrderDtos.PlaceOrderRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(orderService.placeOrder(principal.userId(), idempotencyKey, request));
    }

    @GetMapping
    public ResponseEntity<List<OrderDtos.OrderResponse>> listMyOrders(
            @AuthenticationPrincipal AuthenticatedUser principal) {
        return ResponseEntity.ok(orderService.listCustomerOrders(principal.userId()));
    }

    @GetMapping("/{id}")
    public ResponseEntity<OrderDtos.OrderResponse> getOrder(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable UUID id) {
        return ResponseEntity.ok(orderService.getCustomerOrder(principal.userId(), id));
    }

    @PostMapping("/{id}/cancel")
    public ResponseEntity<OrderDtos.OrderResponse> cancelOrder(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable UUID id,
            @Valid @RequestBody(required = false) OrderDtos.CancelOrderRequest request) {
        String reason = request != null ? request.reason() : null;
        return ResponseEntity.ok(orderService.cancelCustomerOrder(principal.userId(), id, reason));
    }

    @PostMapping("/{id}/reorder")
    public ResponseEntity<OrderDtos.OrderQuoteResponse> reorderPreview(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable UUID id) {
        return ResponseEntity.ok(orderService.reorderPreview(principal.userId(), id));
    }
}
