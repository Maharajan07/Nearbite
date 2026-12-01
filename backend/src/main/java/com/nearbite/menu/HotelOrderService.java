package com.nearbite.menu;

import com.nearbite.common.error.ApiException;
import com.nearbite.common.validation.TextSanitizer;
import com.nearbite.delivery.DeliveryService;
import com.nearbite.order.Order;
import com.nearbite.order.OrderDtos;
import com.nearbite.order.OrderRepository;
import com.nearbite.order.OrderStateMachine;
import com.nearbite.order.OrderStatus;
import com.nearbite.order.OrderViewMapper;
import com.nearbite.user.UserRole;
import com.nearbite.vendor.Vendor;
import com.nearbite.vendor.VendorRepository;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class HotelOrderService {

    private final VendorRepository vendorRepository;
    private final OrderRepository orderRepository;
    private final OrderStateMachine stateMachine;
    private final DeliveryService deliveryService;
    private final OrderViewMapper orderViewMapper;

    public HotelOrderService(
            VendorRepository vendorRepository,
            OrderRepository orderRepository,
            OrderStateMachine stateMachine,
            DeliveryService deliveryService,
            OrderViewMapper orderViewMapper) {
        this.vendorRepository = vendorRepository;
        this.orderRepository = orderRepository;
        this.stateMachine = stateMachine;
        this.deliveryService = deliveryService;
        this.orderViewMapper = orderViewMapper;
    }

    @Transactional(readOnly = true)
    public List<OrderDtos.OrderResponse> listHotelOrders(UUID ownerUserId) {
        Vendor vendor = requireVendor(ownerUserId);
        List<Order> orders = orderRepository.findByVendorIdOrderByPlacedAtDesc(vendor.getId());
        return orderViewMapper.toResponseList(orders, false);
    }

    @Transactional
    public OrderDtos.OrderResponse acceptOrder(UUID ownerUserId, UUID orderId) {
        return transitionHotelOrder(ownerUserId, orderId, OrderStatus.ACCEPTED, "Accepted by hotel");
    }

    @Transactional
    public OrderDtos.OrderResponse rejectOrder(UUID ownerUserId, UUID orderId, String reason) {
        String cleanReason = TextSanitizer.sanitizeRequired(reason, 3, 500, "Rejection reason");
        return transitionHotelOrder(ownerUserId, orderId, OrderStatus.REJECTED, cleanReason);
    }

    @Transactional
    public OrderDtos.OrderResponse markPreparing(UUID ownerUserId, UUID orderId) {
        return transitionHotelOrder(ownerUserId, orderId, OrderStatus.PREPARING, "Preparing food");
    }

    @Transactional
    public OrderDtos.OrderResponse markReady(UUID ownerUserId, UUID orderId) {
        Vendor vendor = requireVendor(ownerUserId);
        Order order = orderRepository.findByIdForUpdate(orderId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ORDER_NOT_FOUND", "Order not found"));

        Order updated = stateMachine.transition(
                order,
                OrderStatus.READY,
                ownerUserId,
                UserRole.HOTEL_OWNER,
                vendor.getId(),
                "Order ready for pickup");

        deliveryService.ensureSearchingDeliveryAndBroadcast(updated);
        return orderViewMapper.toResponse(updated, false);
    }

    private OrderDtos.OrderResponse transitionHotelOrder(
            UUID ownerUserId,
            UUID orderId,
            OrderStatus targetStatus,
            String note) {
        Vendor vendor = requireVendor(ownerUserId);
        Order order = orderRepository.findByIdForUpdate(orderId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ORDER_NOT_FOUND", "Order not found"));

        Order updated = stateMachine.transition(
                order,
                targetStatus,
                ownerUserId,
                UserRole.HOTEL_OWNER,
                vendor.getId(),
                note);
        return orderViewMapper.toResponse(updated, false);
    }

    private Vendor requireVendor(UUID ownerUserId) {
        return vendorRepository.findFirstByOwnerUserId(ownerUserId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "HOTEL_NOT_FOUND", "Hotel not found"));
    }
}
