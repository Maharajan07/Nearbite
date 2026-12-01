package com.nearbite.order;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.nearbite.common.error.ApiException;
import com.nearbite.user.UserRole;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;

class OrderStateMachineTest {

    private OrderRepository orderRepository;
    private OrderStatusHistoryRepository historyRepository;
    private ApplicationEventPublisher eventPublisher;
    private OrderStateMachine stateMachine;

    private UUID customerId;
    private UUID otherCustomerId;
    private UUID vendorId;
    private UUID otherVendorId;
    private UUID ownerId;
    private UUID riderId;
    private UUID adminId;

    @BeforeEach
    void setUp() {
        orderRepository = mock(OrderRepository.class);
        historyRepository = mock(OrderStatusHistoryRepository.class);
        eventPublisher = mock(ApplicationEventPublisher.class);
        stateMachine = new OrderStateMachine(orderRepository, historyRepository, eventPublisher);

        when(orderRepository.saveAndFlush(any(Order.class))).thenAnswer(inv -> inv.getArgument(0));
        when(historyRepository.save(any(OrderStatusHistory.class))).thenAnswer(inv -> inv.getArgument(0));

        customerId = UUID.randomUUID();
        otherCustomerId = UUID.randomUUID();
        vendorId = UUID.randomUUID();
        otherVendorId = UUID.randomUUID();
        ownerId = UUID.randomUUID();
        riderId = UUID.randomUUID();
        adminId = UUID.randomUUID();
    }

    @ParameterizedTest
    @CsvSource({
            "PLACED,ACCEPTED,HOTEL_OWNER",
            "PLACED,ACCEPTED,ADMIN",
            "PLACED,REJECTED,HOTEL_OWNER",
            "PLACED,REJECTED,ADMIN",
            "PLACED,CANCELLED,CUSTOMER",
            "PLACED,CANCELLED,ADMIN",
            "ACCEPTED,PREPARING,HOTEL_OWNER",
            "ACCEPTED,PREPARING,ADMIN",
            "ACCEPTED,CANCELLED,ADMIN",
            "PREPARING,READY,HOTEL_OWNER",
            "PREPARING,READY,ADMIN",
            "PREPARING,CANCELLED,ADMIN",
            "READY,PICKED_UP,DELIVERY_PARTNER",
            "READY,PICKED_UP,ADMIN",
            "PICKED_UP,DELIVERED,DELIVERY_PARTNER",
            "PICKED_UP,DELIVERED,ADMIN"
    })
    void validTransitionsUpdateOrderRecordHistoryAndPublishEvent(
            OrderStatus fromStatus,
            OrderStatus toStatus,
            UserRole role) {
        Order order = makeOrder(fromStatus);
        UUID actorId = switch (role) {
            case CUSTOMER -> customerId;
            case HOTEL_OWNER -> ownerId;
            case DELIVERY_PARTNER -> riderId;
            case ADMIN -> adminId;
        };
        UUID actorVendor = role == UserRole.HOTEL_OWNER ? vendorId : null;

        Order updated = stateMachine.transition(order, toStatus, actorId, role, actorVendor, "step");

        assertThat(updated.getStatus()).isEqualTo(toStatus);
        switch (toStatus) {
            case ACCEPTED -> assertThat(updated.getAcceptedAt()).isNotNull();
            case READY -> assertThat(updated.getReadyAt()).isNotNull();
            case PICKED_UP -> assertThat(updated.getPickedUpAt()).isNotNull();
            case DELIVERED -> assertThat(updated.getDeliveredAt()).isNotNull();
            case CANCELLED, REJECTED -> {
                assertThat(updated.getCancelledBy()).isEqualTo(actorId);
                assertThat(updated.getCancelledReason()).isEqualTo("step");
            }
            default -> {
            }
        }

        ArgumentCaptor<OrderStatusHistory> historyCaptor = ArgumentCaptor.forClass(OrderStatusHistory.class);
        verify(historyRepository).save(historyCaptor.capture());
        assertThat(historyCaptor.getValue().getFromStatus()).isEqualTo(fromStatus);
        assertThat(historyCaptor.getValue().getToStatus()).isEqualTo(toStatus);
        assertThat(historyCaptor.getValue().getChangedBy()).isEqualTo(actorId);

        ArgumentCaptor<OrderStatusChangedEvent> eventCaptor = ArgumentCaptor.forClass(OrderStatusChangedEvent.class);
        verify(eventPublisher).publishEvent(eventCaptor.capture());
        assertThat(eventCaptor.getValue().fromStatus()).isEqualTo(fromStatus);
        assertThat(eventCaptor.getValue().toStatus()).isEqualTo(toStatus);
        assertThat(eventCaptor.getValue().orderId()).isEqualTo(order.getId());
    }

    @ParameterizedTest
    @CsvSource({
            "PLACED,PREPARING",
            "PLACED,READY",
            "PLACED,PICKED_UP",
            "PLACED,DELIVERED",
            "ACCEPTED,PLACED",
            "ACCEPTED,READY",
            "ACCEPTED,PICKED_UP",
            "ACCEPTED,DELIVERED",
            "ACCEPTED,REJECTED",
            "PREPARING,ACCEPTED",
            "PREPARING,PICKED_UP",
            "PREPARING,DELIVERED",
            "READY,PREPARING",
            "READY,DELIVERED",
            "READY,CANCELLED",
            "PICKED_UP,READY",
            "PICKED_UP,CANCELLED",
            "DELIVERED,PICKED_UP",
            "DELIVERED,CANCELLED",
            "CANCELLED,PLACED",
            "CANCELLED,ACCEPTED",
            "REJECTED,PLACED",
            "REJECTED,ACCEPTED"
    })
    void invalidStateEdgesAreRejectedWithConflict(OrderStatus fromStatus, OrderStatus toStatus) {
        Order order = makeOrder(fromStatus);

        assertThatThrownBy(() -> stateMachine.transition(order, toStatus, adminId, UserRole.ADMIN, null, "bad"))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> {
                    ApiException apiEx = (ApiException) ex;
                    assertThat(apiEx.getStatus()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(apiEx.getCode()).isEqualTo("INVALID_STATE_TRANSITION");
                });
    }

    @ParameterizedTest
    @CsvSource({
            "PLACED,ACCEPTED,CUSTOMER",
            "PLACED,ACCEPTED,DELIVERY_PARTNER",
            "PLACED,REJECTED,CUSTOMER",
            "PLACED,REJECTED,DELIVERY_PARTNER",
            "PLACED,CANCELLED,HOTEL_OWNER",
            "PLACED,CANCELLED,DELIVERY_PARTNER",
            "ACCEPTED,PREPARING,CUSTOMER",
            "ACCEPTED,PREPARING,DELIVERY_PARTNER",
            "ACCEPTED,CANCELLED,CUSTOMER",
            "ACCEPTED,CANCELLED,HOTEL_OWNER",
            "PREPARING,READY,CUSTOMER",
            "PREPARING,READY,DELIVERY_PARTNER",
            "PREPARING,CANCELLED,CUSTOMER",
            "PREPARING,CANCELLED,HOTEL_OWNER",
            "READY,PICKED_UP,CUSTOMER",
            "READY,PICKED_UP,HOTEL_OWNER",
            "PICKED_UP,DELIVERED,CUSTOMER",
            "PICKED_UP,DELIVERED,HOTEL_OWNER"
    })
    void disallowedRoleForValidEdgeReturnsForbidden(
            OrderStatus fromStatus,
            OrderStatus toStatus,
            UserRole role) {
        Order order = makeOrder(fromStatus);
        UUID actorId = switch (role) {
            case CUSTOMER -> customerId;
            case HOTEL_OWNER -> ownerId;
            case DELIVERY_PARTNER -> riderId;
            case ADMIN -> adminId;
        };

        assertThatThrownBy(() -> stateMachine.transition(order, toStatus, actorId, role, vendorId, "no"))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> {
                    ApiException apiEx = (ApiException) ex;
                    assertThat(apiEx.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
                    assertThat(apiEx.getCode()).isEqualTo("ROLE_NOT_PERMITTED");
                });
    }

    @Test
    void hotelOwnerCannotMutateAnotherHotelsOrder() {
        Order order = makeOrder(OrderStatus.PLACED);

        assertThatThrownBy(() ->
                stateMachine.transition(order, OrderStatus.ACCEPTED, ownerId, UserRole.HOTEL_OWNER, otherVendorId, "hijack"))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> {
                    ApiException apiEx = (ApiException) ex;
                    assertThat(apiEx.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
                    assertThat(apiEx.getCode()).isEqualTo("OWNERSHIP_VIOLATION");
                });
    }

    @Test
    void customerCannotCancelAnotherCustomersOrder() {
        Order order = makeOrder(OrderStatus.PLACED);

        assertThatThrownBy(() ->
                stateMachine.transition(order, OrderStatus.CANCELLED, otherCustomerId, UserRole.CUSTOMER, null, "hijack"))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> {
                    ApiException apiEx = (ApiException) ex;
                    assertThat(apiEx.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
                    assertThat(apiEx.getCode()).isEqualTo("OWNERSHIP_VIOLATION");
                });
    }

    private Order makeOrder(OrderStatus status) {
        Order order = new Order();
        order.setId(UUID.randomUUID());
        order.setOrderNumber("NB-1001");
        order.setCustomerId(customerId);
        order.setVendorId(vendorId);
        order.setStatus(status);
        order.setPlacedAt(Instant.now());
        return order;
    }
}
