package com.nearbite.notification;

import com.nearbite.delivery.Delivery;
import com.nearbite.delivery.DeliveryDtos;
import com.nearbite.delivery.DeliveryRepository;
import com.nearbite.order.OrderDtos;
import com.nearbite.order.OrderStatus;
import com.nearbite.order.OrderStatusChangedEvent;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Component
public class OrderRealtimeNotifier {

    public record OrderStatusRealtimeMessage(
            UUID orderId,
            String orderNumber,
            UUID vendorId,
            UUID customerId,
            OrderStatus fromStatus,
            OrderStatus toStatus,
            Instant changedAt,
            String note
    ) {
    }

    public record OfferBroadcastMessage(
            String type,
            UUID orderId,
            DeliveryDtos.RiderOfferView offer
    ) {
    }

    private final SimpMessagingTemplate messagingTemplate;
    private final DeliveryRepository deliveryRepository;

    public OrderRealtimeNotifier(
            SimpMessagingTemplate messagingTemplate,
            DeliveryRepository deliveryRepository) {
        this.messagingTemplate = messagingTemplate;
        this.deliveryRepository = deliveryRepository;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onOrderStatusChanged(OrderStatusChangedEvent event) {
        OrderStatusRealtimeMessage payload = new OrderStatusRealtimeMessage(
                event.orderId(),
                event.orderNumber(),
                event.vendorId(),
                event.customerId(),
                event.fromStatus(),
                event.toStatus(),
                event.changedAt(),
                event.note());

        messagingTemplate.convertAndSend("/topic/orders/" + event.orderId(), payload);
        messagingTemplate.convertAndSend("/topic/customer/" + event.customerId() + "/orders", payload);
        messagingTemplate.convertAndSend("/topic/hotel/" + event.vendorId() + "/orders", payload);
        messagingTemplate.convertAndSend("/topic/admin/orders", payload);

        deliveryRepository.findByOrderId(event.orderId())
                .map(Delivery::getPartnerId)
                .ifPresent(partnerId -> messagingTemplate.convertAndSend(
                        "/topic/rider/" + partnerId + "/deliveries", payload));
    }

    public void notifyAfterCommit(Runnable action) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    action.run();
                }
            });
        } else {
            action.run();
        }
    }

    public void notifyRiderOffer(UUID partnerId, DeliveryDtos.RiderOfferView offer) {
        notifyAfterCommit(() -> messagingTemplate.convertAndSend(
                "/topic/rider/" + partnerId + "/offers",
                new OfferBroadcastMessage("OFFER_AVAILABLE", offer.orderId(), offer)));
    }

    public void notifyOfferTaken(UUID orderId, List<UUID> otherPartnerIds) {
        notifyAfterCommit(() -> {
            OfferBroadcastMessage msg = new OfferBroadcastMessage("OFFER_TAKEN", orderId, null);
            for (UUID partnerId : otherPartnerIds) {
                messagingTemplate.convertAndSend("/topic/rider/" + partnerId + "/offers", msg);
            }
        });
    }

    public void notifyRiderAssigned(
            UUID orderId,
            UUID customerId,
            UUID vendorId,
            UUID partnerId,
            String note,
            Instant now) {
        notifyAfterCommit(() -> {
            OrderStatusRealtimeMessage msg = new OrderStatusRealtimeMessage(
                    orderId, null, vendorId, customerId, null, null, now, note);
            messagingTemplate.convertAndSend("/topic/orders/" + orderId, msg);
            messagingTemplate.convertAndSend("/topic/hotel/" + vendorId + "/orders", msg);
            messagingTemplate.convertAndSend("/topic/admin/orders", msg);
            messagingTemplate.convertAndSend("/topic/rider/" + partnerId + "/deliveries", msg);
        });
    }

    public void notifyOrderLocation(UUID orderId, OrderDtos.RiderLocationView location) {
        messagingTemplate.convertAndSend("/topic/orders/" + orderId + "/location", location);
    }

    public void notifyAdminAlert(AdminAlert alert) {
        notifyAfterCommit(() -> messagingTemplate.convertAndSend("/topic/admin/alerts", alert));
    }
}
