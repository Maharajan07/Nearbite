package com.nearbite.delivery;

import com.nearbite.common.distance.DistanceService;
import com.nearbite.common.error.ApiException;
import com.nearbite.common.settings.AppSetting;
import com.nearbite.common.settings.AppSettingRepository;
import com.nearbite.notification.AdminAlert;
import com.nearbite.notification.AdminAlertRepository;
import com.nearbite.notification.AdminAlertType;
import com.nearbite.notification.OrderRealtimeNotifier;
import com.nearbite.order.Order;
import com.nearbite.order.OrderItem;
import com.nearbite.order.OrderItemRepository;
import com.nearbite.order.OrderRepository;
import com.nearbite.order.OrderStateMachine;
import com.nearbite.order.OrderStatus;
import com.nearbite.order.PaymentStatus;
import com.nearbite.user.User;
import com.nearbite.user.UserRepository;
import com.nearbite.user.UserRole;
import com.nearbite.vendor.ApprovalStatus;
import com.nearbite.vendor.Vendor;
import com.nearbite.vendor.VendorRepository;
import java.security.MessageDigest;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class DeliveryService {

    private static final Logger log = LoggerFactory.getLogger(DeliveryService.class);
    private static final List<DeliveryStatus> ACTIVE_DELIVERY_STATUSES =
            List.of(DeliveryStatus.ASSIGNED, DeliveryStatus.PICKED_UP);

    private final DeliveryPartnerRepository partnerRepository;
    private final DeliveryRepository deliveryRepository;
    private final OrderRepository orderRepository;
    private final OrderItemRepository orderItemRepository;
    private final VendorRepository vendorRepository;
    private final UserRepository userRepository;
    private final AppSettingRepository settingRepository;
    private final AdminAlertRepository alertRepository;
    private final OrderStateMachine stateMachine;
    private final DistanceService distanceService;
    private final RiderLocationService locationService;
    private final OrderRealtimeNotifier notifier;
    private final Clock clock;

    public DeliveryService(
            DeliveryPartnerRepository partnerRepository,
            DeliveryRepository deliveryRepository,
            OrderRepository orderRepository,
            OrderItemRepository orderItemRepository,
            VendorRepository vendorRepository,
            UserRepository userRepository,
            AppSettingRepository settingRepository,
            AdminAlertRepository alertRepository,
            OrderStateMachine stateMachine,
            DistanceService distanceService,
            RiderLocationService locationService,
            OrderRealtimeNotifier notifier,
            Clock clock) {
        this.partnerRepository = partnerRepository;
        this.deliveryRepository = deliveryRepository;
        this.orderRepository = orderRepository;
        this.orderItemRepository = orderItemRepository;
        this.vendorRepository = vendorRepository;
        this.userRepository = userRepository;
        this.settingRepository = settingRepository;
        this.alertRepository = alertRepository;
        this.stateMachine = stateMachine;
        this.distanceService = distanceService;
        this.locationService = locationService;
        this.notifier = notifier;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public DeliveryDtos.RiderProfileView getRiderProfile(UUID userId) {
        DeliveryPartner partner = requirePartnerByUser(userId);
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "USER_NOT_FOUND", "User not found"));

        List<Delivery> activeList = deliveryRepository
                .findByPartnerIdAndStatusInOrderByAssignedAtDesc(partner.getId(), ACTIVE_DELIVERY_STATUSES);
        DeliveryDtos.RiderDeliveryView activeView = activeList.isEmpty() ? null : toRiderDeliveryView(activeList.getFirst());

        Instant startOfToday = LocalDate.now(clock.withZone(ZoneOffset.UTC)).atStartOfDay().toInstant(ZoneOffset.UTC);
        List<Delivery> delivered = deliveryRepository
                .findByPartnerIdAndStatusOrderByUpdatedAtDesc(partner.getId(), DeliveryStatus.DELIVERED);
        int todayEarnings = 0;
        int completedToday = 0;
        for (Delivery d : delivered) {
            if (!d.getUpdatedAt().isBefore(startOfToday)) {
                todayEarnings += d.getEarningsPaise();
                completedToday++;
            }
        }

        return new DeliveryDtos.RiderProfileView(
                partner.getId(),
                user.getName(),
                user.getPhone(),
                partner.getVehicleType(),
                partner.getVehicleNumber(),
                partner.getStatus().name(),
                partner.isOnline(),
                partner.getLastLat(),
                partner.getLastLng(),
                todayEarnings,
                completedToday,
                activeView);
    }

    @Transactional
    public DeliveryDtos.RiderProfileView toggleOnline(UUID userId, DeliveryDtos.ToggleOnlineRequest req) {
        DeliveryPartner partner = requireApprovedPartnerByUser(userId);
        partner.setOnline(req.online());
        if (req.lat() != null && req.lng() != null) {
            partner.setLastLat(req.lat());
            partner.setLastLng(req.lng());
            partner.setLastLocationAt(clock.instant());
        }
        partnerRepository.saveAndFlush(partner);
        return getRiderProfile(userId);
    }

    @Transactional
    public void ensureSearchingDeliveryAndBroadcast(Order order) {
        Delivery delivery = deliveryRepository.findByOrderId(order.getId()).orElse(null);
        if (delivery == null) {
            delivery = new Delivery();
            delivery.setOrderId(order.getId());
            delivery.setStatus(DeliveryStatus.SEARCHING);
            delivery.setEarningsPaise(order.getDeliveryFeePaise());
            delivery = deliveryRepository.saveAndFlush(delivery);
        }
        if (delivery.getStatus() != DeliveryStatus.SEARCHING || delivery.getPartnerId() != null) {
            return;
        }

        Vendor vendor = vendorRepository.findById(order.getVendorId()).orElse(null);
        if (vendor == null) {
            return;
        }
        int itemCount = orderItemRepository.findByOrderIdOrderByCreatedAtAsc(order.getId())
                .stream().mapToInt(OrderItem::getQuantity).sum();
        double radiusKm = readDoubleSetting("rider_broadcast_radius_km", 7.0);

        List<DeliveryPartner> onlineApproved = partnerRepository.findByStatusAndIsOnlineTrue(ApprovalStatus.APPROVED);
        for (DeliveryPartner rider : onlineApproved) {
            if (rider.getLastLat() == null || rider.getLastLng() == null) {
                continue;
            }
            if (deliveryRepository.existsByPartnerIdAndStatusIn(rider.getId(), ACTIVE_DELIVERY_STATUSES)) {
                continue;
            }
            double distKm = Math.round(
                    distanceService.distanceKm(vendor.getLat(), vendor.getLng(), rider.getLastLat(), rider.getLastLng()) * 10.0) / 10.0;
            if (distKm <= radiusKm) {
                notifier.notifyRiderOffer(
                        rider.getId(),
                        new DeliveryDtos.RiderOfferView(
                                order.getId(),
                                order.getOrderNumber(),
                                vendor.getName(),
                                vendor.getAddressText(),
                                vendor.getLat(),
                                vendor.getLng(),
                                distKm,
                                order.getDeliveryAddressSnapshot().label(),
                                delivery.getEarningsPaise(),
                                itemCount,
                                order.getReadyAt()));
            }
        }
    }

    @Transactional(readOnly = true)
    public List<DeliveryDtos.RiderOfferView> listNearbyOffers(UUID userId) {
        DeliveryPartner rider = requireApprovedPartnerByUser(userId);
        if (!rider.isOnline() || rider.getLastLat() == null || rider.getLastLng() == null) {
            return List.of();
        }
        if (deliveryRepository.existsByPartnerIdAndStatusIn(rider.getId(), ACTIVE_DELIVERY_STATUSES)) {
            return List.of();
        }
        double radiusKm = readDoubleSetting("rider_broadcast_radius_km", 7.0);

        List<DeliveryDtos.RiderOfferView> result = new ArrayList<>();
        for (Delivery delivery : deliveryRepository.findByStatusOrderByCreatedAtAsc(DeliveryStatus.SEARCHING)) {
            if (delivery.getPartnerId() != null) {
                continue;
            }
            Order order = orderRepository.findById(delivery.getOrderId()).orElse(null);
            if (order == null || order.getStatus() != OrderStatus.READY) {
                continue;
            }
            Vendor vendor = vendorRepository.findById(order.getVendorId()).orElse(null);
            if (vendor == null) {
                continue;
            }
            double distKm = Math.round(
                    distanceService.distanceKm(vendor.getLat(), vendor.getLng(), rider.getLastLat(), rider.getLastLng()) * 10.0) / 10.0;
            if (distKm <= radiusKm) {
                int itemCount = orderItemRepository.findByOrderIdOrderByCreatedAtAsc(order.getId())
                        .stream().mapToInt(OrderItem::getQuantity).sum();
                result.add(new DeliveryDtos.RiderOfferView(
                        order.getId(),
                        order.getOrderNumber(),
                        vendor.getName(),
                        vendor.getAddressText(),
                        vendor.getLat(),
                        vendor.getLng(),
                        distKm,
                        order.getDeliveryAddressSnapshot().label(),
                        delivery.getEarningsPaise(),
                        itemCount,
                        order.getReadyAt()));
            }
        }
        return result;
    }

    @Transactional
    public DeliveryDtos.RiderDeliveryView acceptOffer(UUID userId, UUID orderId) {
        DeliveryPartner partner = requireApprovedPartnerByUser(userId);
        if (!partner.isOnline()) {
            throw new ApiException(HttpStatus.CONFLICT, "RIDER_OFFLINE", "Go online before accepting deliveries");
        }
        if (deliveryRepository.existsByPartnerIdAndStatusIn(partner.getId(), ACTIVE_DELIVERY_STATUSES)) {
            throw new ApiException(HttpStatus.CONFLICT, "ALREADY_ON_ACTIVE_DELIVERY", "Finish your current delivery first");
        }

        Delivery delivery = deliveryRepository.findByOrderIdForUpdate(orderId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "OFFER_NOT_FOUND", "Delivery offer not found"));

        Order order = orderRepository.findByIdForUpdate(orderId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ORDER_NOT_FOUND", "Order not found"));
        if (order.getStatus() != OrderStatus.READY) {
            throw new ApiException(HttpStatus.CONFLICT, "ORDER_NOT_READY", "Order is no longer available for pickup");
        }
        if (delivery.getPartnerId() != null || delivery.getStatus() != DeliveryStatus.SEARCHING) {
            throw new ApiException(HttpStatus.CONFLICT, "OFFER_ALREADY_TAKEN", "Another rider has already accepted this delivery");
        }

        Instant now = clock.instant();
        delivery.setPartnerId(partner.getId());
        delivery.setStatus(DeliveryStatus.ASSIGNED);
        delivery.setAssignedAt(now);
        deliveryRepository.saveAndFlush(delivery);

        List<UUID> otherPartnerIds = partnerRepository.findByStatusAndIsOnlineTrue(ApprovalStatus.APPROVED).stream()
                .map(DeliveryPartner::getId)
                .filter(id -> !id.equals(partner.getId()))
                .toList();
        notifier.notifyOfferTaken(orderId, otherPartnerIds);
        notifier.notifyRiderAssigned(orderId, order.getCustomerId(), order.getVendorId(), partner.getId(), "Rider assigned", now);

        return toRiderDeliveryView(delivery);
    }

    @Transactional
    public DeliveryDtos.RiderDeliveryView markPickedUp(UUID userId, UUID orderId) {
        DeliveryPartner partner = requireApprovedPartnerByUser(userId);
        Delivery delivery = deliveryRepository.findByOrderIdForUpdate(orderId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "DELIVERY_NOT_FOUND", "Delivery not found"));
        if (!partner.getId().equals(delivery.getPartnerId())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "OWNERSHIP_VIOLATION", "This delivery belongs to another rider");
        }

        Order order = orderRepository.findByIdForUpdate(orderId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ORDER_NOT_FOUND", "Order not found"));

        stateMachine.transition(order, OrderStatus.PICKED_UP, userId, UserRole.DELIVERY_PARTNER, null, "Picked up from hotel");
        delivery.setStatus(DeliveryStatus.PICKED_UP);
        deliveryRepository.saveAndFlush(delivery);

        return toRiderDeliveryView(delivery);
    }

    @Transactional(noRollbackFor = ApiException.class)
    public DeliveryDtos.RiderDeliveryView markDelivered(UUID userId, UUID orderId, String enteredCode) {
        DeliveryPartner partner = requireApprovedPartnerByUser(userId);
        Delivery delivery = deliveryRepository.findByOrderIdForUpdate(orderId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "DELIVERY_NOT_FOUND", "Delivery not found"));
        if (!partner.getId().equals(delivery.getPartnerId())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "OWNERSHIP_VIOLATION", "This delivery belongs to another rider");
        }

        Order order = orderRepository.findByIdForUpdate(orderId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ORDER_NOT_FOUND", "Order not found"));
        if (order.getStatus() != OrderStatus.PICKED_UP) {
            throw new ApiException(HttpStatus.CONFLICT, "INVALID_STATE_TRANSITION", "Order must be PICKED_UP before delivery");
        }
        if (order.isDeliveryCodeLocked()) {
            throw new ApiException(
                    HttpStatus.LOCKED,
                    "DELIVERY_CODE_LOCKED",
                    "Too many incorrect delivery code attempts. Contact support.");
        }

        String candidate = enteredCode != null ? enteredCode.trim() : "";
        boolean matches = MessageDigest.isEqual(
                candidate.getBytes(StandardCharsets.UTF_8),
                order.getDeliveryCode().getBytes(StandardCharsets.UTF_8));

        if (!matches) {
            int maxAttempts = readIntSetting("delivery_code_max_attempts", 5);
            int nextAttempts = order.getDeliveryCodeAttempts() + 1;
            order.setDeliveryCodeAttempts(nextAttempts);
            log.warn("Invalid delivery code attempt {}/{} for order {}", nextAttempts, maxAttempts, order.getOrderNumber());

            if (nextAttempts >= maxAttempts) {
                order.setDeliveryCodeLocked(true);
                orderRepository.saveAndFlush(order);
                createAdminAlertIfAbsent(
                        AdminAlertType.DELIVERY_CODE_LOCKED,
                        order.getId(),
                        order.getVendorId(),
                        "Delivery code locked after " + nextAttempts + " failed attempts on " + order.getOrderNumber());
                throw new ApiException(
                        HttpStatus.LOCKED,
                        "DELIVERY_CODE_LOCKED",
                        "Too many incorrect delivery code attempts. Admin has been alerted.");
            }

            orderRepository.saveAndFlush(order);
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_DELIVERY_CODE",
                    "Incorrect 4-digit delivery code",
                    null,
                    Map.of("remainingAttempts", maxAttempts - nextAttempts));
        }

        stateMachine.transition(order, OrderStatus.DELIVERED, userId, UserRole.DELIVERY_PARTNER, null, "Delivered to customer");
        order.setPaymentStatus(PaymentStatus.PAID);
        orderRepository.saveAndFlush(order);

        delivery.setStatus(DeliveryStatus.DELIVERED);
        deliveryRepository.saveAndFlush(delivery);
        locationService.clearForOrder(orderId);

        return toRiderDeliveryView(delivery);
    }

    @Transactional
    public void adminAssignRider(UUID adminUserId, UUID orderId, UUID partnerId) {
        Order order = orderRepository.findByIdForUpdate(orderId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ORDER_NOT_FOUND", "Order not found"));
        if (order.getStatus() == OrderStatus.DELIVERED
                || order.getStatus() == OrderStatus.CANCELLED
                || order.getStatus() == OrderStatus.REJECTED) {
            throw new ApiException(HttpStatus.CONFLICT, "ORDER_TERMINAL", "Cannot assign rider to a finished order");
        }

        DeliveryPartner partner = partnerRepository.findById(partnerId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "RIDER_NOT_FOUND", "Delivery partner not found"));
        if (partner.getStatus() != ApprovalStatus.APPROVED) {
            throw new ApiException(HttpStatus.CONFLICT, "RIDER_NOT_APPROVED", "Only approved delivery partners can be assigned");
        }

        Delivery delivery = deliveryRepository.findByOrderIdForUpdate(orderId).orElseGet(() -> {
            Delivery d = new Delivery();
            d.setOrderId(orderId);
            d.setEarningsPaise(order.getDeliveryFeePaise());
            return d;
        });

        Instant now = clock.instant();
        delivery.setPartnerId(partner.getId());
        if (delivery.getStatus() == DeliveryStatus.SEARCHING || delivery.getStatus() == DeliveryStatus.CANCELLED) {
            delivery.setStatus(order.getStatus() == OrderStatus.PICKED_UP ? DeliveryStatus.PICKED_UP : DeliveryStatus.ASSIGNED);
        }
        delivery.setAssignedAt(now);
        deliveryRepository.saveAndFlush(delivery);

        if (order.isDeliveryCodeLocked()) {
            order.setDeliveryCodeLocked(false);
            order.setDeliveryCodeAttempts(0);
            orderRepository.saveAndFlush(order);
        }

        notifier.notifyRiderAssigned(
                orderId,
                order.getCustomerId(),
                order.getVendorId(),
                partner.getId(),
                "Rider assigned by admin",
                now);
    }

    @Transactional
    public void cancelDeliveryForOrder(UUID orderId) {
        deliveryRepository.findByOrderId(orderId).ifPresent(d -> {
            if (d.getStatus() != DeliveryStatus.DELIVERED && d.getStatus() != DeliveryStatus.CANCELLED) {
                d.setStatus(DeliveryStatus.CANCELLED);
                deliveryRepository.save(d);
            }
        });
        locationService.clearForOrder(orderId);
    }

    public AdminAlert createAdminAlertIfAbsent(
            AdminAlertType type,
            UUID orderId,
            UUID vendorId,
            String message) {
        AdminAlert alert = alertRepository.findByOrderIdAndAlertType(orderId, type).orElse(null);
        if (alert != null) {
            return alert;
        }
        AdminAlert created = new AdminAlert();
        created.setAlertType(type);
        created.setOrderId(orderId);
        created.setVendorId(vendorId);
        created.setMessage(message);
        created = alertRepository.saveAndFlush(created);
        notifier.notifyAdminAlert(created);
        return created;
    }

    private DeliveryDtos.RiderDeliveryView toRiderDeliveryView(Delivery delivery) {
        Order order = orderRepository.findById(delivery.getOrderId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ORDER_NOT_FOUND", "Order not found"));
        Vendor vendor = vendorRepository.findById(order.getVendorId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "HOTEL_NOT_FOUND", "Hotel not found"));
        User customer = userRepository.findById(order.getCustomerId()).orElse(null);
        List<OrderItem> items = orderItemRepository.findByOrderIdOrderByCreatedAtAsc(order.getId());
        int itemCount = items.stream().mapToInt(OrderItem::getQuantity).sum();
        List<String> summaries = items.stream().map(i -> i.getQuantity() + "x " + i.getNameSnapshot()).toList();

        return new DeliveryDtos.RiderDeliveryView(
                delivery.getId(),
                order.getId(),
                order.getOrderNumber(),
                order.getStatus(),
                delivery.getStatus(),
                vendor.getName(),
                vendor.getAddressText(),
                vendor.getPhone(),
                vendor.getLat(),
                vendor.getLng(),
                customer != null ? customer.getName() : "Customer",
                customer != null ? customer.getPhone() : null,
                order.getDeliveryAddressSnapshot(),
                order.getTotalPaise(),
                delivery.getEarningsPaise(),
                itemCount,
                summaries,
                order.isDeliveryCodeLocked(),
                delivery.getAssignedAt(),
                order.getPickedUpAt(),
                order.getDeliveredAt());
    }

    private DeliveryPartner requirePartnerByUser(UUID userId) {
        return partnerRepository.findByUserId(userId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "RIDER_NOT_FOUND", "Delivery partner profile not found"));
    }

    private DeliveryPartner requireApprovedPartnerByUser(UUID userId) {
        DeliveryPartner partner = requirePartnerByUser(userId);
        if (partner.getStatus() != ApprovalStatus.APPROVED) {
            throw new ApiException(HttpStatus.FORBIDDEN, "RIDER_NOT_APPROVED", "Your delivery partner account is not approved");
        }
        return partner;
    }

    private double readDoubleSetting(String key, double fallback) {
        return settingRepository.findById(key)
                .map(AppSetting::getValue)
                .map(v -> {
                    try {
                        return Double.parseDouble(v);
                    } catch (NumberFormatException ex) {
                        return fallback;
                    }
                })
                .orElse(fallback);
    }

    private int readIntSetting(String key, int fallback) {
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
