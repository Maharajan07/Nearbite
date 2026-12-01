package com.nearbite.admin;

import com.nearbite.common.error.ApiException;
import com.nearbite.common.validation.TextSanitizer;
import com.nearbite.delivery.DeliveryPartner;
import com.nearbite.delivery.DeliveryPartnerRepository;
import com.nearbite.delivery.DeliveryRepository;
import com.nearbite.delivery.DeliveryService;
import com.nearbite.delivery.DeliveryStatus;
import com.nearbite.notification.AdminAlert;
import com.nearbite.notification.AdminAlertRepository;
import com.nearbite.order.Order;
import com.nearbite.order.OrderDtos;
import com.nearbite.order.OrderRepository;
import com.nearbite.order.OrderStateMachine;
import com.nearbite.order.OrderStatus;
import com.nearbite.order.OrderViewMapper;
import com.nearbite.user.User;
import com.nearbite.user.UserRepository;
import com.nearbite.user.UserRole;
import com.nearbite.vendor.ApprovalStatus;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AdminOrderService {

    public record ApprovedRiderSummary(
            UUID partnerId,
            String name,
            String phone,
            String vehicleType,
            String vehicleNumber,
            boolean online,
            boolean busy
    ) {
    }

    private static final List<DeliveryStatus> ACTIVE_DELIVERY =
            List.of(DeliveryStatus.ASSIGNED, DeliveryStatus.PICKED_UP);

    private final OrderRepository orderRepository;
    private final OrderViewMapper orderViewMapper;
    private final OrderStateMachine stateMachine;
    private final DeliveryService deliveryService;
    private final DeliveryPartnerRepository partnerRepository;
    private final DeliveryRepository deliveryRepository;
    private final UserRepository userRepository;
    private final AdminAlertRepository alertRepository;

    public AdminOrderService(
            OrderRepository orderRepository,
            OrderViewMapper orderViewMapper,
            OrderStateMachine stateMachine,
            DeliveryService deliveryService,
            DeliveryPartnerRepository partnerRepository,
            DeliveryRepository deliveryRepository,
            UserRepository userRepository,
            AdminAlertRepository alertRepository) {
        this.orderRepository = orderRepository;
        this.orderViewMapper = orderViewMapper;
        this.stateMachine = stateMachine;
        this.deliveryService = deliveryService;
        this.partnerRepository = partnerRepository;
        this.deliveryRepository = deliveryRepository;
        this.userRepository = userRepository;
        this.alertRepository = alertRepository;
    }

    @Transactional(readOnly = true)
    public List<OrderDtos.OrderResponse> listAllOrders() {
        return orderViewMapper.toResponseList(orderRepository.findAllByOrderByPlacedAtDesc(), true);
    }

    @Transactional(readOnly = true)
    public List<AdminAlert> listAlerts() {
        return alertRepository.findAllByOrderByCreatedAtDesc();
    }

    @Transactional
    public AdminAlert acknowledgeAlert(UUID alertId) {
        AdminAlert alert = alertRepository.findById(alertId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ALERT_NOT_FOUND", "Alert not found"));
        alert.setAcknowledged(true);
        return alertRepository.saveAndFlush(alert);
    }

    @Transactional(readOnly = true)
    public List<ApprovedRiderSummary> listApprovedRiders() {
        List<DeliveryPartner> approved = partnerRepository.findByStatusOrderByCreatedAtDesc(ApprovalStatus.APPROVED);
        return approved.stream()
                .map(p -> {
                    User u = userRepository.findById(p.getUserId()).orElse(null);
                    boolean busy = deliveryRepository.existsByPartnerIdAndStatusIn(p.getId(), ACTIVE_DELIVERY);
                    return new ApprovedRiderSummary(
                            p.getId(),
                            u != null ? u.getName() : "Rider",
                            u != null ? u.getPhone() : null,
                            p.getVehicleType(),
                            p.getVehicleNumber(),
                            p.isOnline(),
                            busy);
                })
                .toList();
    }

    @Transactional
    public OrderDtos.OrderResponse assignOrReassignRider(UUID adminUserId, UUID orderId, UUID partnerId) {
        deliveryService.adminAssignRider(adminUserId, orderId, partnerId);
        Order order = orderRepository.findById(orderId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ORDER_NOT_FOUND", "Order not found"));
        return orderViewMapper.toResponse(order, true);
    }

    @Transactional
    public OrderDtos.OrderResponse forceCancelOrder(UUID adminUserId, UUID orderId, String reason) {
        Order order = orderRepository.findByIdForUpdate(orderId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ORDER_NOT_FOUND", "Order not found"));
        String cleanReason = TextSanitizer.sanitize(reason, 500);
        Order updated = stateMachine.transition(
                order,
                OrderStatus.CANCELLED,
                adminUserId,
                UserRole.ADMIN,
                null,
                cleanReason != null ? cleanReason : "Cancelled by admin");
        deliveryService.cancelDeliveryForOrder(orderId);
        return orderViewMapper.toResponse(updated, true);
    }
}
