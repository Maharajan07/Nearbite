package com.nearbite.order;

import com.nearbite.common.distance.DistanceService;
import com.nearbite.common.error.ApiException;
import com.nearbite.common.validation.TextSanitizer;
import com.nearbite.menu.MenuItem;
import com.nearbite.menu.MenuItemRepository;
import com.nearbite.user.Address;
import com.nearbite.user.AddressRepository;
import com.nearbite.user.User;
import com.nearbite.user.UserRepository;
import com.nearbite.user.UserRole;
import com.nearbite.vendor.ApprovalStatus;
import com.nearbite.vendor.Vendor;
import com.nearbite.vendor.VendorRepository;
import com.nearbite.vendor.VendorType;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class OrderService {

    private final OrderRepository orderRepository;
    private final OrderItemRepository orderItemRepository;
    private final OrderStatusHistoryRepository historyRepository;
    private final OrderStateMachine stateMachine;
    private final DeliveryFeeService deliveryFeeService;
    private final OrderRateLimiter rateLimiter;
    private final VendorRepository vendorRepository;
    private final MenuItemRepository menuItemRepository;
    private final AddressRepository addressRepository;
    private final UserRepository userRepository;
    private final DistanceService distanceService;
    private final JdbcTemplate jdbcTemplate;
    private final TransactionTemplate transactionTemplate;
    private final SecureRandom secureRandom = new SecureRandom();

    public OrderService(
            OrderRepository orderRepository,
            OrderItemRepository orderItemRepository,
            OrderStatusHistoryRepository historyRepository,
            OrderStateMachine stateMachine,
            DeliveryFeeService deliveryFeeService,
            OrderRateLimiter rateLimiter,
            VendorRepository vendorRepository,
            MenuItemRepository menuItemRepository,
            AddressRepository addressRepository,
            UserRepository userRepository,
            DistanceService distanceService,
            JdbcTemplate jdbcTemplate,
            TransactionTemplate transactionTemplate) {
        this.orderRepository = orderRepository;
        this.orderItemRepository = orderItemRepository;
        this.historyRepository = historyRepository;
        this.stateMachine = stateMachine;
        this.deliveryFeeService = deliveryFeeService;
        this.rateLimiter = rateLimiter;
        this.vendorRepository = vendorRepository;
        this.menuItemRepository = menuItemRepository;
        this.addressRepository = addressRepository;
        this.userRepository = userRepository;
        this.distanceService = distanceService;
        this.jdbcTemplate = jdbcTemplate;
        this.transactionTemplate = transactionTemplate;
    }

    @Transactional(readOnly = true)
    public OrderDtos.OrderQuoteResponse quoteOrder(UUID customerId, OrderDtos.QuoteOrderRequest req) {
        Vendor vendor = vendorRepository.findById(req.vendorId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "HOTEL_NOT_FOUND", "Hotel not found"));
        DeliveryAddressSnapshot snapshot = resolveAddressSnapshot(customerId, req.addressId(), req.address());
        return evaluatePricing(vendor, snapshot, req.items());
    }

    public OrderDtos.OrderResponse placeOrder(
            UUID customerId,
            String idempotencyKey,
            OrderDtos.PlaceOrderRequest req) {
        if (idempotencyKey == null || idempotencyKey.isBlank() || idempotencyKey.length() > 128) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_IDEMPOTENCY_KEY",
                    "Idempotency-Key header is required (max 128 chars)");
        }
        String key = idempotencyKey.trim();

        Optional<Order> existing = orderRepository.findByIdempotencyKey(key);
        if (existing.isPresent()) {
            return verifySameCustomerAndMap(existing.get(), customerId);
        }

        rateLimiter.checkAllowed(customerId);

        try {
            OrderDtos.OrderResponse created = transactionTemplate.execute(
                    status -> executePlacementTransaction(customerId, key, req));
            if (created == null) {
                throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "ORDER_FAILED", "Order placement failed");
            }
            return created;
        } catch (DataIntegrityViolationException ex) {
            // Concurrent placement with identical Idempotency-Key: losing thread fetches the committed order.
            Order winner = orderRepository.findByIdempotencyKey(key)
                    .orElseThrow(() -> ex);
            return verifySameCustomerAndMap(winner, customerId);
        }
    }

    @Transactional(readOnly = true)
    public List<OrderDtos.OrderResponse> listCustomerOrders(UUID customerId) {
        List<Order> orders = orderRepository.findByCustomerIdOrderByPlacedAtDesc(customerId);
        Map<UUID, String> vendorNames = vendorRepository.findAllById(
                        orders.stream().map(Order::getVendorId).collect(Collectors.toSet()))
                .stream()
                .collect(Collectors.toMap(Vendor::getId, Vendor::getName));
        return orders.stream()
                .map(o -> toOrderResponse(o, vendorNames.getOrDefault(o.getVendorId(), "Hotel")))
                .toList();
    }

    @Transactional(readOnly = true)
    public OrderDtos.OrderResponse getCustomerOrder(UUID customerId, UUID orderId) {
        Order order = orderRepository.findById(orderId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ORDER_NOT_FOUND", "Order not found"));
        if (!order.getCustomerId().equals(customerId)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "OWNERSHIP_VIOLATION", "You do not own this order");
        }
        String vendorName = vendorRepository.findById(order.getVendorId()).map(Vendor::getName).orElse("Hotel");
        return toOrderResponse(order, vendorName);
    }

    @Transactional
    public OrderDtos.OrderResponse cancelCustomerOrder(UUID customerId, UUID orderId, String reason) {
        Order order = orderRepository.findById(orderId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ORDER_NOT_FOUND", "Order not found"));
        String cleanReason = TextSanitizer.sanitize(reason, 500);
        Order updated = stateMachine.transition(
                order,
                OrderStatus.CANCELLED,
                customerId,
                UserRole.CUSTOMER,
                null,
                cleanReason != null ? cleanReason : "Cancelled by customer");
        String vendorName = vendorRepository.findById(updated.getVendorId()).map(Vendor::getName).orElse("Hotel");
        return toOrderResponse(updated, vendorName);
    }

    @Transactional(readOnly = true)
    public OrderDtos.OrderQuoteResponse reorderPreview(UUID customerId, UUID orderId) {
        Order order = orderRepository.findById(orderId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ORDER_NOT_FOUND", "Order not found"));
        if (!order.getCustomerId().equals(customerId)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "OWNERSHIP_VIOLATION", "You do not own this order");
        }
        Vendor vendor = vendorRepository.findById(order.getVendorId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "HOTEL_NOT_FOUND", "Hotel not found"));
        List<OrderDtos.OrderLineRequest> lines = orderItemRepository.findByOrderIdOrderByCreatedAtAsc(orderId)
                .stream()
                .filter(i -> i.getMenuItemId() != null)
                .map(i -> new OrderDtos.OrderLineRequest(i.getMenuItemId(), i.getQuantity(), i.getUnitPricePaiseSnapshot()))
                .toList();
        return evaluatePricing(vendor, order.getDeliveryAddressSnapshot(), lines);
    }

    private OrderDtos.OrderResponse executePlacementTransaction(
            UUID customerId,
            String idempotencyKey,
            OrderDtos.PlaceOrderRequest req) {
        PaymentMethod method = req.paymentMethod() != null ? req.paymentMethod() : PaymentMethod.COD;
        if (method != PaymentMethod.COD) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "PAYMENT_METHOD_UNAVAILABLE",
                    "Only Cash on Delivery (COD) is currently enabled");
        }

        User customer = userRepository.findById(customerId)
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "USER_NOT_FOUND", "User not found"));
        if (!customer.isActive() || customer.getPhone() == null || customer.getPhone().isBlank()) {
            throw new ApiException(
                    HttpStatus.FORBIDDEN,
                    "PHONE_VERIFICATION_REQUIRED",
                    "A verified mobile phone number is required before placing an order");
        }

        Vendor vendor = vendorRepository.findById(req.vendorId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "HOTEL_NOT_FOUND", "Hotel not found"));
        DeliveryAddressSnapshot snapshot = resolveAddressSnapshot(customerId, req.addressId(), req.address());
        OrderDtos.OrderQuoteResponse quote = evaluatePricing(vendor, snapshot, req.items());

        if (!quote.hotelOpen()) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    "HOTEL_CLOSED",
                    "This hotel is currently closed or unavailable",
                    null,
                    quote);
        }
        if (quote.hasChanges()) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    "PRICE_OR_AVAILABILITY_CHANGED",
                    "Menu prices or item availability changed. Please review your cart.",
                    null,
                    quote);
        }
        if (!quote.withinRadius()) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "OUTSIDE_DELIVERY_RADIUS",
                    String.format("Delivery address is %.1f km away (max %.1f km from hotel)",
                            quote.distanceKm(), quote.maxRadiusKm()),
                    null,
                    quote);
        }
        if (!quote.minOrderMet()) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "MIN_ORDER_NOT_MET",
                    "Minimum order amount is ₹" + (quote.minOrderAmountPaise() / 100),
                    null,
                    quote);
        }

        Long seqVal = jdbcTemplate.queryForObject("SELECT nextval('order_number_seq')", Long.class);
        String orderNumber = "NB-" + (seqVal != null ? seqVal : System.currentTimeMillis());
        String deliveryCode = String.format("%04d", 1000 + secureRandom.nextInt(9000));
        Instant now = Instant.now();

        Order order = new Order();
        order.setOrderNumber(orderNumber);
        order.setCustomerId(customerId);
        order.setVendorId(vendor.getId());
        order.setDeliveryAddressSnapshot(snapshot);
        order.setStatus(OrderStatus.PLACED);
        order.setPaymentMethod(PaymentMethod.COD);
        order.setPaymentStatus(PaymentStatus.PENDING);
        order.setSubtotalPaise(quote.subtotalPaise());
        order.setDeliveryFeePaise(quote.deliveryFeePaise());
        order.setTotalPaise(quote.totalPaise());
        order.setDeliveryCode(deliveryCode);
        order.setIdempotencyKey(idempotencyKey);
        order.setPlacedAt(now);
        order = orderRepository.saveAndFlush(order);

        List<OrderItem> savedItems = new ArrayList<>();
        for (OrderDtos.VerifiedCartItemView line : quote.items()) {
            OrderItem item = new OrderItem();
            item.setOrderId(order.getId());
            item.setMenuItemId(line.menuItemId());
            item.setNameSnapshot(line.name());
            item.setUnitPricePaiseSnapshot(line.currentPricePaise());
            item.setQuantity(line.quantity());
            item.setLineTotalPaise(line.lineTotalPaise());
            savedItems.add(orderItemRepository.save(item));
        }
        orderItemRepository.flush();

        stateMachine.recordInitialPlacement(order, customerId);
        return toOrderResponse(order, vendor.getName(), savedItems);
    }

    private OrderDtos.OrderQuoteResponse evaluatePricing(
            Vendor vendor,
            DeliveryAddressSnapshot snapshot,
            List<OrderDtos.OrderLineRequest> requestedLines) {
        if (requestedLines == null || requestedLines.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "EMPTY_CART", "At least one item is required");
        }

        // Deduplicate quantities if same menuItemId appears multiple times
        Map<UUID, Integer> qtyByItem = new LinkedHashMap<>();
        Map<UUID, Integer> expectedPriceByItem = new LinkedHashMap<>();
        for (OrderDtos.OrderLineRequest line : requestedLines) {
            qtyByItem.merge(line.menuItemId(), line.quantity(), Integer::sum);
            if (line.expectedUnitPricePaise() != null) {
                expectedPriceByItem.putIfAbsent(line.menuItemId(), line.expectedUnitPricePaise());
            }
        }

        Map<UUID, MenuItem> dbItemsById = menuItemRepository.findByVendorIdOrderBySortOrderAscCreatedAtAsc(vendor.getId())
                .stream()
                .collect(Collectors.toMap(MenuItem::getId, Function.identity()));

        boolean hotelOpen = vendor.getVendorType() == VendorType.FOOD
                && vendor.getStatus() == ApprovalStatus.APPROVED
                && vendor.isOpen();

        boolean hasChanges = false;
        int subtotalPaise = 0;
        List<OrderDtos.VerifiedCartItemView> verified = new ArrayList<>();

        for (Map.Entry<UUID, Integer> entry : qtyByItem.entrySet()) {
            UUID itemId = entry.getKey();
            int qty = entry.getValue();
            MenuItem dbItem = dbItemsById.get(itemId);
            if (dbItem == null) {
                hasChanges = true;
                verified.add(new OrderDtos.VerifiedCartItemView(
                        itemId, "Unavailable item", 0, qty, 0, false, true, true, null));
                continue;
            }

            boolean available = dbItem.isAvailable();
            Integer expectedPrice = expectedPriceByItem.get(itemId);
            boolean priceChanged = expectedPrice != null && !expectedPrice.equals(dbItem.getPricePaise());
            if (!available || priceChanged) {
                hasChanges = true;
            }

            int lineTotal = available ? dbItem.getPricePaise() * qty : 0;
            subtotalPaise += lineTotal;
            verified.add(new OrderDtos.VerifiedCartItemView(
                    dbItem.getId(),
                    dbItem.getName(),
                    dbItem.getPricePaise(),
                    qty,
                    lineTotal,
                    available,
                    priceChanged,
                    dbItem.isVeg(),
                    dbItem.getImageThumbUrl() != null ? dbItem.getImageThumbUrl() : dbItem.getImageUrl()));
        }

        // Distance is ALWAYS calculated from the hotel to the delivery address (never from center point).
        double distKm = Math.round(
                distanceService.distanceKm(vendor.getLat(), vendor.getLng(), snapshot.lat(), snapshot.lng()) * 10.0) / 10.0;
        DeliveryFeeService.DeliveryFeeConfig feeConfig = deliveryFeeService.loadConfig();
        boolean withinRadius = distKm <= feeConfig.radiusKm();
        int deliveryFeePaise = deliveryFeeService.computeFeePaise(distKm, feeConfig);
        boolean minOrderMet = subtotalPaise >= vendor.getMinOrderAmount();
        int totalPaise = subtotalPaise + deliveryFeePaise;

        return new OrderDtos.OrderQuoteResponse(
                vendor.getId(),
                vendor.getName(),
                hotelOpen,
                withinRadius,
                distKm,
                feeConfig.radiusKm(),
                vendor.getMinOrderAmount(),
                minOrderMet,
                subtotalPaise,
                deliveryFeePaise,
                totalPaise,
                hasChanges,
                verified);
    }

    private DeliveryAddressSnapshot resolveAddressSnapshot(
            UUID customerId,
            UUID addressId,
            OrderDtos.InlineAddressRequest inline) {
        if (addressId != null) {
            Address saved = addressRepository.findByIdAndUserId(addressId, customerId)
                    .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ADDRESS_NOT_FOUND", "Saved address not found"));
            return new DeliveryAddressSnapshot(
                    saved.getLabel(),
                    saved.getLat(),
                    saved.getLng(),
                    saved.getLandmarkText(),
                    saved.getFullText());
        }
        if (inline != null) {
            return new DeliveryAddressSnapshot(
                    TextSanitizer.sanitizeRequired(inline.label(), 1, 50, "Address label"),
                    inline.lat(),
                    inline.lng(),
                    TextSanitizer.sanitizeRequired(inline.landmarkText(), 3, 255, "Landmark"),
                    TextSanitizer.sanitize(inline.fullText(), 500));
        }
        throw new ApiException(
                HttpStatus.BAD_REQUEST,
                "DELIVERY_ADDRESS_REQUIRED",
                "Select a saved address or provide a map pin and landmark");
    }

    private OrderDtos.OrderResponse verifySameCustomerAndMap(Order order, UUID customerId) {
        if (!order.getCustomerId().equals(customerId)) {
            throw new ApiException(HttpStatus.CONFLICT, "IDEMPOTENCY_CONFLICT", "Idempotency-Key already used");
        }
        String vendorName = vendorRepository.findById(order.getVendorId()).map(Vendor::getName).orElse("Hotel");
        return toOrderResponse(order, vendorName);
    }

    private OrderDtos.OrderResponse toOrderResponse(Order order, String vendorName) {
        return toOrderResponse(order, vendorName, orderItemRepository.findByOrderIdOrderByCreatedAtAsc(order.getId()));
    }

    private OrderDtos.OrderResponse toOrderResponse(Order order, String vendorName, List<OrderItem> items) {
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
                order.getDeliveryCode(),
                order.getPlacedAt(),
                order.getAcceptedAt(),
                order.getReadyAt(),
                order.getPickedUpAt(),
                order.getDeliveredAt(),
                order.getCancelledReason(),
                itemViews,
                historyViews);
    }
}
