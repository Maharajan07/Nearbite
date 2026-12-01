package com.nearbite.order;

import com.nearbite.common.settings.AppSetting;
import com.nearbite.common.settings.AppSettingRepository;
import com.nearbite.delivery.Delivery;
import com.nearbite.delivery.DeliveryRepository;
import com.nearbite.delivery.DeliveryService;
import com.nearbite.notification.AdminAlertType;
import com.nearbite.user.UserRole;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

@Component
public class OrderTimeoutScheduler {

    private static final Logger log = LoggerFactory.getLogger(OrderTimeoutScheduler.class);

    private final OrderRepository orderRepository;
    private final DeliveryRepository deliveryRepository;
    private final AppSettingRepository settingRepository;
    private final OrderStateMachine stateMachine;
    private final DeliveryService deliveryService;
    private final TransactionTemplate transactionTemplate;
    private final Clock clock;

    public OrderTimeoutScheduler(
            OrderRepository orderRepository,
            DeliveryRepository deliveryRepository,
            AppSettingRepository settingRepository,
            OrderStateMachine stateMachine,
            DeliveryService deliveryService,
            TransactionTemplate transactionTemplate,
            Clock clock) {
        this.orderRepository = orderRepository;
        this.deliveryRepository = deliveryRepository;
        this.settingRepository = settingRepository;
        this.stateMachine = stateMachine;
        this.deliveryService = deliveryService;
        this.transactionTemplate = transactionTemplate;
        this.clock = clock;
    }

    @Scheduled(fixedDelayString = "${nearbite.order.timeout-poll-ms:30000}")
    public void processTimeouts() {
        Instant now = clock.instant();
        int acceptAlertMins = readInt("hotel_accept_alert_minutes", 3);
        int autoCancelMins = readInt("hotel_auto_cancel_minutes", 6);
        int readyAlertMins = readInt("rider_pickup_alert_minutes", 5);

        handleUnacceptedAlerts(now.minus(Duration.ofMinutes(acceptAlertMins)), now, acceptAlertMins);
        handleAutoCancel(now.minus(Duration.ofMinutes(autoCancelMins)), autoCancelMins);
        handleReadyNoRiderAlerts(now.minus(Duration.ofMinutes(readyAlertMins)), now, readyAlertMins);
    }

    private void handleUnacceptedAlerts(Instant cutoff, Instant now, int minutes) {
        List<Order> candidates = orderRepository.findUnacceptedForAlert(OrderStatus.PLACED, cutoff);
        for (Order candidate : candidates) {
            UUID orderId = candidate.getId();
            transactionTemplate.executeWithoutResult(status -> {
                Order locked = orderRepository.findByIdForUpdate(orderId).orElse(null);
                if (locked == null || locked.getStatus() != OrderStatus.PLACED || locked.getAcceptAlertSentAt() != null) {
                    return;
                }
                locked.setAcceptAlertSentAt(now);
                orderRepository.saveAndFlush(locked);
                deliveryService.createAdminAlertIfAbsent(
                        AdminAlertType.HOTEL_ACCEPT_OVERDUE,
                        locked.getId(),
                        locked.getVendorId(),
                        "Order " + locked.getOrderNumber() + " awaiting hotel acceptance for over " + minutes + " minutes");
                log.warn("Admin alerted for unaccepted order {}", locked.getOrderNumber());
            });
        }
    }

    private void handleAutoCancel(Instant cutoff, int minutes) {
        List<Order> candidates = orderRepository.findUnacceptedForCancel(OrderStatus.PLACED, cutoff);
        for (Order candidate : candidates) {
            UUID orderId = candidate.getId();
            transactionTemplate.executeWithoutResult(status -> {
                Order locked = orderRepository.findByIdForUpdate(orderId).orElse(null);
                if (locked == null || locked.getStatus() != OrderStatus.PLACED) {
                    return;
                }
                stateMachine.transition(
                        locked,
                        OrderStatus.CANCELLED,
                        null,
                        UserRole.ADMIN,
                        null,
                        "Auto-cancelled: hotel did not accept within " + minutes + " minutes");
                deliveryService.cancelDeliveryForOrder(orderId);
                log.info("Auto-cancelled unaccepted order {}", locked.getOrderNumber());
            });
        }
    }

    private void handleReadyNoRiderAlerts(Instant cutoff, Instant now, int minutes) {
        List<Order> candidates = orderRepository.findReadyWithoutRiderForAlert(OrderStatus.READY, cutoff);
        for (Order candidate : candidates) {
            UUID orderId = candidate.getId();
            transactionTemplate.executeWithoutResult(status -> {
                Order locked = orderRepository.findByIdForUpdate(orderId).orElse(null);
                if (locked == null || locked.getStatus() != OrderStatus.READY || locked.getReadyAlertSentAt() != null) {
                    return;
                }
                Delivery delivery = deliveryRepository.findByOrderId(orderId).orElse(null);
                if (delivery != null && delivery.getPartnerId() != null) {
                    return;
                }
                locked.setReadyAlertSentAt(now);
                orderRepository.saveAndFlush(locked);
                deliveryService.createAdminAlertIfAbsent(
                        AdminAlertType.NO_RIDER_FOR_READY_ORDER,
                        locked.getId(),
                        locked.getVendorId(),
                        "Order " + locked.getOrderNumber() + " has been READY without a rider for over " + minutes + " minutes");
                log.warn("Admin alerted for READY order without rider {}", locked.getOrderNumber());
            });
        }
    }

    private int readInt(String key, int fallback) {
        return settingRepository.findById(key)
                .map(AppSetting::getValue)
                .map(v -> {
                    try {
                        return Integer.parseInt(v);
                    } catch (NumberFormatException ex) {
                        return fallback;
                    }
                })
                .orElse(fallback);
    }
}
