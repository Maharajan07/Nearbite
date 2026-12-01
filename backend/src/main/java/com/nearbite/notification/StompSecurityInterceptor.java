package com.nearbite.notification;

import com.nearbite.auth.AuthenticatedUser;
import com.nearbite.auth.JwtService;
import com.nearbite.delivery.Delivery;
import com.nearbite.delivery.DeliveryPartner;
import com.nearbite.delivery.DeliveryPartnerRepository;
import com.nearbite.delivery.DeliveryRepository;
import com.nearbite.delivery.DeliveryStatus;
import com.nearbite.order.Order;
import com.nearbite.order.OrderRepository;
import com.nearbite.user.User;
import com.nearbite.user.UserRepository;
import com.nearbite.user.UserRole;
import com.nearbite.vendor.ApprovalStatus;
import com.nearbite.vendor.Vendor;
import com.nearbite.vendor.VendorRepository;
import io.jsonwebtoken.JwtException;
import java.security.Principal;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.stereotype.Component;

@Component
public class StompSecurityInterceptor implements ChannelInterceptor {

    private static final String SESSION_EXP_KEY = "nearbite.jwtExp";
    private static final Pattern ORDER_TOPIC = Pattern.compile(
            "^/topic/orders/([0-9a-fA-F-]{36})(?:/location)?$");
    private static final Pattern CUSTOMER_TOPIC = Pattern.compile(
            "^/topic/customer/([0-9a-fA-F-]{36})/orders$");
    private static final Pattern HOTEL_TOPIC = Pattern.compile(
            "^/topic/hotel/([0-9a-fA-F-]{36})/orders$");
    private static final Pattern RIDER_TOPIC = Pattern.compile(
            "^/topic/rider/([0-9a-fA-F-]{36})/(?:offers|deliveries)$");

    private final JwtService jwtService;
    private final UserRepository userRepository;
    private final OrderRepository orderRepository;
    private final VendorRepository vendorRepository;
    private final DeliveryPartnerRepository deliveryPartnerRepository;
    private final DeliveryRepository deliveryRepository;
    private final Clock clock;

    public StompSecurityInterceptor(
            JwtService jwtService,
            UserRepository userRepository,
            OrderRepository orderRepository,
            VendorRepository vendorRepository,
            DeliveryPartnerRepository deliveryPartnerRepository,
            DeliveryRepository deliveryRepository,
            Clock clock) {
        this.jwtService = jwtService;
        this.userRepository = userRepository;
        this.orderRepository = orderRepository;
        this.vendorRepository = vendorRepository;
        this.deliveryPartnerRepository = deliveryPartnerRepository;
        this.deliveryRepository = deliveryRepository;
        this.clock = clock;
    }

    @Override
    public Message<?> preSend(Message<?> message, MessageChannel channel) {
        StompHeaderAccessor accessor = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
        if (accessor == null || accessor.getCommand() == null) {
            return message;
        }

        StompCommand command = accessor.getCommand();
        if (command == StompCommand.CONNECT) {
            authenticateConnect(accessor);
            return message;
        }

        if (command == StompCommand.SUBSCRIBE || command == StompCommand.SEND) {
            AuthenticatedUser actor = requireActiveAuthenticatedActor(accessor);
            String destination = accessor.getDestination();
            if (command == StompCommand.SUBSCRIBE) {
                authorizeSubscribe(actor, destination);
            } else {
                authorizeSend(actor, destination);
            }
        }

        return message;
    }

    private void authenticateConnect(StompHeaderAccessor accessor) {
        String token = extractBearerToken(accessor);
        if (token == null || token.isBlank()) {
            throw new AccessDeniedException("Missing WebSocket JWT token");
        }

        JwtService.ParsedToken parsed;
        try {
            parsed = jwtService.parseWithExpiry(token);
        } catch (JwtException | IllegalArgumentException ex) {
            throw new AccessDeniedException("Invalid or expired WebSocket JWT token");
        }

        User dbUser = userRepository.findById(parsed.user().userId())
                .filter(User::isActive)
                .orElseThrow(() -> new AccessDeniedException("User account inactive or missing"));

        AuthenticatedUser principal = new AuthenticatedUser(
                dbUser.getId(),
                dbUser.getPhone(),
                dbUser.getRole(),
                dbUser.getName(),
                dbUser.getLanguage());

        UsernamePasswordAuthenticationToken auth = new UsernamePasswordAuthenticationToken(
                principal,
                null,
                List.of(new SimpleGrantedAuthority("ROLE_" + principal.role().name())));
        accessor.setUser(auth);

        Map<String, Object> attrs = accessor.getSessionAttributes();
        if (attrs != null) {
            attrs.put(SESSION_EXP_KEY, parsed.expiresAt());
        }
    }

    private AuthenticatedUser requireActiveAuthenticatedActor(StompHeaderAccessor accessor) {
        Principal rawUser = accessor.getUser();
        if (!(rawUser instanceof UsernamePasswordAuthenticationToken auth)
                || !(auth.getPrincipal() instanceof AuthenticatedUser actor)) {
            throw new AccessDeniedException("Unauthenticated STOMP session");
        }

        Map<String, Object> attrs = accessor.getSessionAttributes();
        if (attrs != null && attrs.get(SESSION_EXP_KEY) instanceof Instant exp) {
            if (!clock.instant().isBefore(exp)) {
                throw new AccessDeniedException("JWT_EXPIRED");
            }
        }
        return actor;
    }

    private void authorizeSubscribe(AuthenticatedUser actor, String destination) {
        if (destination == null || destination.isBlank()) {
            throw new AccessDeniedException("Destination is required");
        }

        if (destination.startsWith("/user/queue/")) {
            return;
        }

        if (destination.startsWith("/topic/admin/")) {
            if (actor.role() != UserRole.ADMIN) {
                throw new AccessDeniedException("Admin subscription forbidden");
            }
            return;
        }

        Matcher orderMatcher = ORDER_TOPIC.matcher(destination);
        if (orderMatcher.matches()) {
            UUID orderId = UUID.fromString(orderMatcher.group(1));
            if (!canAccessOrderTopic(actor, orderId)) {
                throw new AccessDeniedException("Order topic subscription forbidden");
            }
            return;
        }

        Matcher customerMatcher = CUSTOMER_TOPIC.matcher(destination);
        if (customerMatcher.matches()) {
            UUID customerId = UUID.fromString(customerMatcher.group(1));
            if (actor.role() == UserRole.ADMIN
                    || (actor.role() == UserRole.CUSTOMER && actor.userId().equals(customerId))) {
                return;
            }
            throw new AccessDeniedException("Customer topic subscription forbidden");
        }

        Matcher hotelMatcher = HOTEL_TOPIC.matcher(destination);
        if (hotelMatcher.matches()) {
            UUID vendorId = UUID.fromString(hotelMatcher.group(1));
            if (actor.role() == UserRole.ADMIN || ownsVendor(actor, vendorId)) {
                return;
            }
            throw new AccessDeniedException("Hotel topic subscription forbidden");
        }

        Matcher riderMatcher = RIDER_TOPIC.matcher(destination);
        if (riderMatcher.matches()) {
            UUID partnerId = UUID.fromString(riderMatcher.group(1));
            if (actor.role() == UserRole.ADMIN || ownsApprovedPartner(actor, partnerId)) {
                return;
            }
            throw new AccessDeniedException("Rider topic subscription forbidden");
        }

        throw new AccessDeniedException("Unknown or disallowed STOMP destination: " + destination);
    }

    private void authorizeSend(AuthenticatedUser actor, String destination) {
        if ("/app/rider/location".equals(destination)) {
            if (actor.role() != UserRole.DELIVERY_PARTNER) {
                throw new AccessDeniedException("Only delivery partners can stream location");
            }
            return;
        }
        throw new AccessDeniedException("STOMP SEND destination not allowed");
    }

    private boolean canAccessOrderTopic(AuthenticatedUser actor, UUID orderId) {
        if (actor.role() == UserRole.ADMIN) {
            return true;
        }
        Optional<Order> orderOpt = orderRepository.findById(orderId);
        if (orderOpt.isEmpty()) {
            return false;
        }
        Order order = orderOpt.get();
        return switch (actor.role()) {
            case CUSTOMER -> order.getCustomerId().equals(actor.userId());
            case HOTEL_OWNER -> ownsVendor(actor, order.getVendorId());
            case DELIVERY_PARTNER -> isAssignedRider(actor, orderId);
            case ADMIN -> true;
        };
    }

    private boolean ownsVendor(AuthenticatedUser actor, UUID vendorId) {
        if (actor.role() != UserRole.HOTEL_OWNER) {
            return false;
        }
        Optional<Vendor> vendor = vendorRepository.findFirstByOwnerUserId(actor.userId());
        return vendor.map(v -> v.getId().equals(vendorId)).orElse(false);
    }

    private boolean ownsApprovedPartner(AuthenticatedUser actor, UUID partnerId) {
        if (actor.role() != UserRole.DELIVERY_PARTNER) {
            return false;
        }
        return deliveryPartnerRepository.findByUserId(actor.userId())
                .filter(p -> p.getStatus() == ApprovalStatus.APPROVED && p.getId().equals(partnerId))
                .isPresent();
    }

    private boolean isAssignedRider(AuthenticatedUser actor, UUID orderId) {
        Optional<DeliveryPartner> partnerOpt = deliveryPartnerRepository.findByUserId(actor.userId())
                .filter(p -> p.getStatus() == ApprovalStatus.APPROVED);
        if (partnerOpt.isEmpty()) {
            return false;
        }
        UUID partnerId = partnerOpt.get().getId();
        Optional<Delivery> deliveryOpt = deliveryRepository.findByOrderId(orderId);
        return deliveryOpt
                .filter(d -> partnerId.equals(d.getPartnerId()) && d.getStatus() != DeliveryStatus.CANCELLED)
                .isPresent();
    }

    private String extractBearerToken(StompHeaderAccessor accessor) {
        String auth = accessor.getFirstNativeHeader("Authorization");
        if (auth == null) {
            auth = accessor.getFirstNativeHeader("authorization");
        }
        if (auth != null && auth.startsWith("Bearer ")) {
            return auth.substring(7).trim();
        }
        String passcode = accessor.getPasscode();
        if (passcode != null && !passcode.isBlank()) {
            return passcode.startsWith("Bearer ") ? passcode.substring(7).trim() : passcode.trim();
        }
        return null;
    }
}
