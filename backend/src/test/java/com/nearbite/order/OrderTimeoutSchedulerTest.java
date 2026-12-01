package com.nearbite.order;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.nearbite.common.settings.AppSetting;
import com.nearbite.common.settings.AppSettingRepository;
import com.nearbite.delivery.Delivery;
import com.nearbite.delivery.DeliveryRepository;
import com.nearbite.delivery.DeliveryService;
import com.nearbite.delivery.DeliveryStatus;
import com.nearbite.notification.AdminAlert;
import com.nearbite.notification.AdminAlertType;
import com.nearbite.user.UserRole;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;

class OrderTimeoutSchedulerTest {

    private static class MutableClock extends Clock {
        private Instant now = Instant.parse("2026-12-01T12:00:00Z");

        void advance(Duration d) {
            now = now.plus(d);
        }

        @Override
        public ZoneId getZone() {
            return ZoneId.of("UTC");
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }

    private OrderRepository orderRepository;
    private OrderStatusHistoryRepository historyRepository;
    private DeliveryRepository deliveryRepository;
    private AppSettingRepository settingRepository;
    private DeliveryService deliveryService;
    private ApplicationEventPublisher eventPublisher;
    private OrderStateMachine stateMachine;
    private MutableClock clock;
    private OrderTimeoutScheduler scheduler;

    @BeforeEach
    void setUp() {
        orderRepository = mock(OrderRepository.class);
        historyRepository = mock(OrderStatusHistoryRepository.class);
        deliveryRepository = mock(DeliveryRepository.class);
        settingRepository = mock(AppSettingRepository.class);
        deliveryService = mock(DeliveryService.class);
        eventPublisher = mock(ApplicationEventPublisher.class);
        clock = new MutableClock();

        when(orderRepository.saveAndFlush(any(Order.class))).thenAnswer(inv -> inv.getArgument(0));
        when(historyRepository.save(any(OrderStatusHistory.class))).thenAnswer(inv -> inv.getArgument(0));
        when(settingRepository.findById("hotel_accept_alert_minutes")).thenReturn(Optional.of(setting("3")));
        when(settingRepository.findById("hotel_auto_cancel_minutes")).thenReturn(Optional.of(setting("6")));
        when(settingRepository.findById("rider_pickup_alert_minutes")).thenReturn(Optional.of(setting("5")));

        stateMachine = new OrderStateMachine(orderRepository, historyRepository, eventPublisher, clock);

        TransactionTemplate txTemplate = new TransactionTemplate() {
            @Override
            public <T> T execute(TransactionCallback<T> action) {
                return action.doInTransaction(mock(TransactionStatus.class));
            }
        };

        scheduler = new OrderTimeoutScheduler(
                orderRepository,
                deliveryRepository,
                settingRepository,
                stateMachine,
                deliveryService,
                txTemplate,
                clock);
    }

    @Test
    void alertsAtThreeMinutesAutoCancelsAtSixMinutesAndIsIdempotentWhenRunTwice() {
        Order placedOrder = new Order();
        placedOrder.setId(UUID.randomUUID());
        placedOrder.setOrderNumber("NB-2001");
        placedOrder.setCustomerId(UUID.randomUUID());
        placedOrder.setVendorId(UUID.randomUUID());
        placedOrder.setStatus(OrderStatus.PLACED);
        placedOrder.setPlacedAt(clock.instant());

        when(orderRepository.findByIdForUpdate(placedOrder.getId())).thenReturn(Optional.of(placedOrder));
        when(orderRepository.findReadyWithoutRiderForAlert(eq(OrderStatus.READY), any())).thenReturn(List.of());
        when(deliveryService.createAdminAlertIfAbsent(any(), any(), any(), any())).thenReturn(new AdminAlert());

        // Advance +3 minutes 10s -> triggers 3-min unaccepted alert once
        clock.advance(Duration.ofSeconds(190));
        when(orderRepository.findUnacceptedForAlert(eq(OrderStatus.PLACED), any())).thenAnswer(inv ->
                placedOrder.getAcceptAlertSentAt() == null ? List.of(placedOrder) : List.of());
        when(orderRepository.findUnacceptedForCancel(eq(OrderStatus.PLACED), any())).thenReturn(List.of());

        scheduler.processTimeouts();
        scheduler.processTimeouts(); // Safe when executed twice

        assertThat(placedOrder.getAcceptAlertSentAt()).isNotNull();
        verify(deliveryService, times(1)).createAdminAlertIfAbsent(
                eq(AdminAlertType.HOTEL_ACCEPT_OVERDUE),
                eq(placedOrder.getId()),
                eq(placedOrder.getVendorId()),
                any());

        // Advance +3 more minutes (total > 6 mins) -> auto-cancels through OrderStateMachine once
        clock.advance(Duration.ofSeconds(190));
        when(orderRepository.findUnacceptedForCancel(eq(OrderStatus.PLACED), any())).thenAnswer(inv ->
                placedOrder.getStatus() == OrderStatus.PLACED ? List.of(placedOrder) : List.of());

        scheduler.processTimeouts();
        scheduler.processTimeouts(); // Running again after cancel is a no-op

        assertThat(placedOrder.getStatus()).isEqualTo(OrderStatus.CANCELLED);
        assertThat(placedOrder.getCancelledReason()).contains("6 minutes");
        verify(historyRepository, times(1)).save(any(OrderStatusHistory.class));
        verify(eventPublisher, times(1)).publishEvent(any(OrderStatusChangedEvent.class));
        verify(deliveryService, times(1)).cancelDeliveryForOrder(placedOrder.getId());
    }

    @Test
    void alertsAdminWhenReadyOrderHasNoRiderAfterFiveMinutesIdempotently() {
        Order readyOrder = new Order();
        readyOrder.setId(UUID.randomUUID());
        readyOrder.setOrderNumber("NB-2002");
        readyOrder.setCustomerId(UUID.randomUUID());
        readyOrder.setVendorId(UUID.randomUUID());
        readyOrder.setStatus(OrderStatus.READY);
        readyOrder.setPlacedAt(clock.instant().minusSeconds(600));
        readyOrder.setReadyAt(clock.instant());

        Delivery unassigned = new Delivery();
        unassigned.setOrderId(readyOrder.getId());
        unassigned.setStatus(DeliveryStatus.SEARCHING);
        unassigned.setPartnerId(null);

        when(orderRepository.findUnacceptedForAlert(any(), any())).thenReturn(List.of());
        when(orderRepository.findUnacceptedForCancel(any(), any())).thenReturn(List.of());
        when(orderRepository.findByIdForUpdate(readyOrder.getId())).thenReturn(Optional.of(readyOrder));
        when(deliveryRepository.findByOrderId(readyOrder.getId())).thenReturn(Optional.of(unassigned));

        clock.advance(Duration.ofSeconds(310));
        when(orderRepository.findReadyWithoutRiderForAlert(eq(OrderStatus.READY), any())).thenAnswer(inv ->
                readyOrder.getReadyAlertSentAt() == null ? List.of(readyOrder) : List.of());

        scheduler.processTimeouts();
        scheduler.processTimeouts();

        assertThat(readyOrder.getReadyAlertSentAt()).isNotNull();
        verify(deliveryService, times(1)).createAdminAlertIfAbsent(
                eq(AdminAlertType.NO_RIDER_FOR_READY_ORDER),
                eq(readyOrder.getId()),
                eq(readyOrder.getVendorId()),
                any());
    }

    private AppSetting setting(String val) {
        AppSetting s = new AppSetting();
        s.setValue(val);
        return s;
    }
}
