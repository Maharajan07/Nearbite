package com.nearbite.order;

import com.nearbite.common.error.ApiException;
import com.nearbite.user.UserRole;
import java.time.Clock;
import java.time.Instant;
import java.util.EnumMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Single authoritative state machine for all order status transitions.
 * Validates allowed state edges + permitted roles, records immutable history rows,
 * and publishes a realtime domain event in the same transaction.
 */
@Service
public class OrderStateMachine {

    private static final Map<OrderStatus, Map<OrderStatus, Set<UserRole>>> ALLOWED_TRANSITIONS;

    static {
        ALLOWED_TRANSITIONS = new EnumMap<>(OrderStatus.class);

        ALLOWED_TRANSITIONS.put(OrderStatus.PLACED, Map.of(
                OrderStatus.ACCEPTED, Set.of(UserRole.HOTEL_OWNER, UserRole.ADMIN),
                OrderStatus.REJECTED, Set.of(UserRole.HOTEL_OWNER, UserRole.ADMIN),
                OrderStatus.CANCELLED, Set.of(UserRole.CUSTOMER, UserRole.ADMIN)
        ));

        ALLOWED_TRANSITIONS.put(OrderStatus.ACCEPTED, Map.of(
                OrderStatus.PREPARING, Set.of(UserRole.HOTEL_OWNER, UserRole.ADMIN),
                OrderStatus.CANCELLED, Set.of(UserRole.ADMIN)
        ));

        ALLOWED_TRANSITIONS.put(OrderStatus.PREPARING, Map.of(
                OrderStatus.READY, Set.of(UserRole.HOTEL_OWNER, UserRole.ADMIN),
                OrderStatus.CANCELLED, Set.of(UserRole.ADMIN)
        ));

        ALLOWED_TRANSITIONS.put(OrderStatus.READY, Map.of(
                OrderStatus.PICKED_UP, Set.of(UserRole.DELIVERY_PARTNER, UserRole.ADMIN)
        ));

        ALLOWED_TRANSITIONS.put(OrderStatus.PICKED_UP, Map.of(
                OrderStatus.DELIVERED, Set.of(UserRole.DELIVERY_PARTNER, UserRole.ADMIN)
        ));
    }

    private final OrderRepository orderRepository;
    private final OrderStatusHistoryRepository historyRepository;
    private final ApplicationEventPublisher eventPublisher;
    private final Clock clock;

    public OrderStateMachine(
            OrderRepository orderRepository,
            OrderStatusHistoryRepository historyRepository,
            ApplicationEventPublisher eventPublisher) {
        this(orderRepository, historyRepository, eventPublisher, Clock.systemUTC());
    }

    @Autowired
    public OrderStateMachine(
            OrderRepository orderRepository,
            OrderStatusHistoryRepository historyRepository,
            ApplicationEventPublisher eventPublisher,
            Clock clock) {
        this.orderRepository = orderRepository;
        this.historyRepository = historyRepository;
        this.eventPublisher = eventPublisher;
        this.clock = clock;
    }

    @Transactional
    public Order transition(
            Order order,
            OrderStatus targetStatus,
            UUID actorUserId,
            UserRole actorRole,
            UUID actorVendorId,
            String note) {
        OrderStatus current = order.getStatus();
        Map<OrderStatus, Set<UserRole>> edges = ALLOWED_TRANSITIONS.get(current);
        if (edges == null || !edges.containsKey(targetStatus)) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    "INVALID_STATE_TRANSITION",
                    "Cannot transition order from " + current + " to " + targetStatus);
        }

        Set<UserRole> permittedRoles = edges.get(targetStatus);
        if (actorRole == null || !permittedRoles.contains(actorRole)) {
            throw new ApiException(
                    HttpStatus.FORBIDDEN,
                    "ROLE_NOT_PERMITTED",
                    "Role " + actorRole + " cannot move order from " + current + " to " + targetStatus);
        }

        enforceActorOwnership(order, actorUserId, actorRole, actorVendorId);

        Instant now = clock.instant();
        order.setStatus(targetStatus);
        switch (targetStatus) {
            case ACCEPTED -> order.setAcceptedAt(now);
            case READY -> order.setReadyAt(now);
            case PICKED_UP -> order.setPickedUpAt(now);
            case DELIVERED -> order.setDeliveredAt(now);
            case CANCELLED, REJECTED -> {
                order.setCancelledBy(actorUserId);
                order.setCancelledReason(note);
            }
            default -> {
            }
        }
        Order saved = orderRepository.saveAndFlush(order);

        recordHistoryAndPublish(saved, current, targetStatus, actorUserId, now, note);
        return saved;
    }

    @Transactional
    public void recordInitialPlacement(Order placedOrder, UUID customerId) {
        recordHistoryAndPublish(
                placedOrder,
                null,
                OrderStatus.PLACED,
                customerId,
                placedOrder.getPlacedAt(),
                "Order placed");
    }

    private void enforceActorOwnership(
            Order order,
            UUID actorUserId,
            UserRole actorRole,
            UUID actorVendorId) {
        if (actorRole == UserRole.CUSTOMER && !order.getCustomerId().equals(actorUserId)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "OWNERSHIP_VIOLATION", "You do not own this order");
        }
        if (actorRole == UserRole.HOTEL_OWNER && (actorVendorId == null || !order.getVendorId().equals(actorVendorId))) {
            throw new ApiException(HttpStatus.FORBIDDEN, "OWNERSHIP_VIOLATION", "This order belongs to another hotel");
        }
    }

    private void recordHistoryAndPublish(
            Order order,
            OrderStatus fromStatus,
            OrderStatus toStatus,
            UUID changedBy,
            Instant changedAt,
            String note) {
        OrderStatusHistory history = new OrderStatusHistory();
        history.setOrderId(order.getId());
        history.setFromStatus(fromStatus);
        history.setToStatus(toStatus);
        history.setChangedBy(changedBy);
        history.setChangedAt(changedAt);
        history.setNote(note);
        historyRepository.save(history);

        eventPublisher.publishEvent(new OrderStatusChangedEvent(
                order.getId(),
                order.getOrderNumber(),
                order.getCustomerId(),
                order.getVendorId(),
                fromStatus,
                toStatus,
                changedBy,
                changedAt,
                note));
    }
}
