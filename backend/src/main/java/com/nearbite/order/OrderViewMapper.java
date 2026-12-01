package com.nearbite.order;

import com.nearbite.delivery.Delivery;
import com.nearbite.delivery.DeliveryPartner;
import com.nearbite.delivery.DeliveryPartnerRepository;
import com.nearbite.delivery.DeliveryRepository;
import com.nearbite.delivery.RiderLocationService;
import com.nearbite.user.User;
import com.nearbite.user.UserRepository;
import com.nearbite.vendor.Vendor;
import com.nearbite.vendor.VendorRepository;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

@Component
public class OrderViewMapper {

    private final VendorRepository vendorRepository;
    private final OrderItemRepository orderItemRepository;
    private final OrderStatusHistoryRepository historyRepository;
    private final DeliveryRepository deliveryRepository;
    private final DeliveryPartnerRepository deliveryPartnerRepository;
    private final UserRepository userRepository;
    private final RiderLocationService riderLocationService;

    public OrderViewMapper(
            VendorRepository vendorRepository,
            OrderItemRepository orderItemRepository,
            OrderStatusHistoryRepository historyRepository,
            DeliveryRepository deliveryRepository,
            DeliveryPartnerRepository deliveryPartnerRepository,
            UserRepository userRepository,
            RiderLocationService riderLocationService) {
        this.vendorRepository = vendorRepository;
        this.orderItemRepository = orderItemRepository;
        this.historyRepository = historyRepository;
        this.deliveryRepository = deliveryRepository;
        this.deliveryPartnerRepository = deliveryPartnerRepository;
        this.userRepository = userRepository;
        this.riderLocationService = riderLocationService;
    }

    public OrderDtos.OrderResponse toResponse(Order order, boolean includeDeliveryCode) {
        String vendorName = vendorRepository.findById(order.getVendorId())
                .map(Vendor::getName)
                .orElse("Hotel");
        return toResponse(
                order,
                vendorName,
                orderItemRepository.findByOrderIdOrderByCreatedAtAsc(order.getId()),
                includeDeliveryCode);
    }

    public OrderDtos.OrderResponse toResponse(
            Order order,
            String vendorName,
            List<OrderItem> items,
            boolean includeDeliveryCode) {
        List<OrderDtos.OrderItemView> itemViews = items.stream()
                .map(i -> new OrderDtos.OrderItemView(
                        i.getId(),
                        i.getMenuItemId(),
                        i.getNameSnapshot(),
                        i.getUnitPricePaiseSnapshot(),
                        i.getQuantity(),
                        i.getLineTotalPaise()))
                .toList();

        List<OrderDtos.OrderStatusHistoryView> historyViews = historyRepository
                .findByOrderIdOrderByChangedAtAsc(order.getId())
                .stream()
                .map(h -> new OrderDtos.OrderStatusHistoryView(
                        h.getFromStatus(), h.getToStatus(), h.getChangedAt(), h.getNote()))
                .toList();

        OrderDtos.AssignedRiderView assignedRider = resolveAssignedRider(order.getId());
        OrderDtos.RiderLocationView location =
                (order.getStatus() == OrderStatus.READY || order.getStatus() == OrderStatus.PICKED_UP)
                        ? riderLocationService.getOrderLocation(order.getId())
                        : null;

        int etaMinutes = estimateEtaMinutes(order.getStatus());

        return new OrderDtos.OrderResponse(
                order.getId(),
                order.getOrderNumber(),
                order.getCustomerId(),
                order.getVendorId(),
                vendorName,
                order.getDeliveryAddressSnapshot(),
                order.getStatus(),
                order.getPaymentMethod(),
                order.getPaymentStatus(),
                order.getSubtotalPaise(),
                order.getDeliveryFeePaise(),
                order.getTotalPaise(),
                includeDeliveryCode ? order.getDeliveryCode() : null,
                order.getPlacedAt(),
                order.getAcceptedAt(),
                order.getReadyAt(),
                order.getPickedUpAt(),
                order.getDeliveredAt(),
                order.getCancelledReason(),
                etaMinutes,
                order.isDeliveryCodeLocked(),
                assignedRider,
                location,
                itemViews,
                historyViews);
    }

    public List<OrderDtos.OrderResponse> toResponseList(List<Order> orders, boolean includeDeliveryCode) {
        if (orders.isEmpty()) {
            return List.of();
        }
        Map<UUID, String> vendorNames = vendorRepository.findAllById(
                        orders.stream().map(Order::getVendorId).collect(Collectors.toSet()))
                .stream()
                .collect(Collectors.toMap(Vendor::getId, Vendor::getName));
        return orders.stream()
                .map(o -> toResponse(
                        o,
                        vendorNames.getOrDefault(o.getVendorId(), "Hotel"),
                        orderItemRepository.findByOrderIdOrderByCreatedAtAsc(o.getId()),
                        includeDeliveryCode))
                .toList();
    }

    private OrderDtos.AssignedRiderView resolveAssignedRider(UUID orderId) {
        return deliveryRepository.findByOrderId(orderId)
                .map(Delivery::getPartnerId)
                .flatMap(deliveryPartnerRepository::findById)
                .map(partner -> {
                    User riderUser = userRepository.findById(partner.getUserId()).orElse(null);
                    return new OrderDtos.AssignedRiderView(
                            partner.getId(),
                            riderUser != null ? riderUser.getName() : "Delivery Partner",
                            riderUser != null ? riderUser.getPhone() : null,
                            partner.getVehicleType(),
                            partner.getVehicleNumber());
                })
                .orElse(null);
    }

    private int estimateEtaMinutes(OrderStatus status) {
        return switch (status) {
            case PLACED -> 30;
            case ACCEPTED -> 25;
            case PREPARING -> 18;
            case READY -> 12;
            case PICKED_UP -> 8;
            case DELIVERED, CANCELLED, REJECTED -> 0;
        };
    }
}
