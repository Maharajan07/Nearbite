package com.nearbite.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.nearbite.auth.AuthProperties;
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
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.security.access.AccessDeniedException;

class StompSecurityInterceptorTest {

    private static class MutableClock extends Clock {
        private Instant current = Instant.now();

        void advance(Duration delta) {
            current = current.plus(delta);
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
            return current;
        }
    }

    private JwtService jwtService;
    private UserRepository userRepository;
    private OrderRepository orderRepository;
    private VendorRepository vendorRepository;
    private DeliveryPartnerRepository partnerRepository;
    private DeliveryRepository deliveryRepository;
    private MutableClock clock;
    private StompSecurityInterceptor interceptor;
    private MessageChannel channel;

    private User customerA;
    private User customerB;
    private User ownerA;
    private User ownerB;
    private User riderA;
    private User riderB;
    private User adminUser;
    private Vendor vendorA;
    private Vendor vendorB;
    private DeliveryPartner partnerA;
    private DeliveryPartner partnerB;
    private Order orderA;

    @BeforeEach
    void setUp() {
        jwtService = new JwtService(new AuthProperties(
                "test-jwt-secret-key-at-least-32-bytes-long-ok", 900, 30, 300, 3, 5, 900, 30, 20, 900));
        userRepository = mock(UserRepository.class);
        orderRepository = mock(OrderRepository.class);
        vendorRepository = mock(VendorRepository.class);
        partnerRepository = mock(DeliveryPartnerRepository.class);
        deliveryRepository = mock(DeliveryRepository.class);
        clock = new MutableClock();
        channel = mock(MessageChannel.class);

        interceptor = new StompSecurityInterceptor(
                jwtService,
                userRepository,
                orderRepository,
                vendorRepository,
                partnerRepository,
                deliveryRepository,
                clock);

        customerA = makeUser("+919000000001", "Customer A", UserRole.CUSTOMER);
        customerB = makeUser("+919000000002", "Customer B", UserRole.CUSTOMER);
        ownerA = makeUser("+919000000003", "Owner A", UserRole.HOTEL_OWNER);
        ownerB = makeUser("+919000000004", "Owner B", UserRole.HOTEL_OWNER);
        riderA = makeUser("+919000000005", "Rider A", UserRole.DELIVERY_PARTNER);
        riderB = makeUser("+919000000006", "Rider B", UserRole.DELIVERY_PARTNER);
        adminUser = makeUser("+919999999999", "Admin", UserRole.ADMIN);

        vendorA = new Vendor();
        vendorA.setId(UUID.randomUUID());
        vendorA.setOwnerUserId(ownerA.getId());
        vendorB = new Vendor();
        vendorB.setId(UUID.randomUUID());
        vendorB.setOwnerUserId(ownerB.getId());
        when(vendorRepository.findFirstByOwnerUserId(ownerA.getId())).thenReturn(Optional.of(vendorA));
        when(vendorRepository.findFirstByOwnerUserId(ownerB.getId())).thenReturn(Optional.of(vendorB));

        partnerA = new DeliveryPartner();
        partnerA.setId(UUID.randomUUID());
        partnerA.setUserId(riderA.getId());
        partnerA.setStatus(ApprovalStatus.APPROVED);
        partnerB = new DeliveryPartner();
        partnerB.setId(UUID.randomUUID());
        partnerB.setUserId(riderB.getId());
        partnerB.setStatus(ApprovalStatus.APPROVED);
        when(partnerRepository.findByUserId(riderA.getId())).thenReturn(Optional.of(partnerA));
        when(partnerRepository.findByUserId(riderB.getId())).thenReturn(Optional.of(partnerB));

        orderA = new Order();
        orderA.setId(UUID.randomUUID());
        orderA.setCustomerId(customerA.getId());
        orderA.setVendorId(vendorA.getId());
        when(orderRepository.findById(orderA.getId())).thenReturn(Optional.of(orderA));

        Delivery delivery = new Delivery();
        delivery.setOrderId(orderA.getId());
        delivery.setPartnerId(partnerA.getId());
        delivery.setStatus(DeliveryStatus.ASSIGNED);
        when(deliveryRepository.findByOrderId(orderA.getId())).thenReturn(Optional.of(delivery));
    }

    @Test
    void rejectsMissingOrInvalidJwtOnConnect() {
        StompHeaderAccessor noAuth = StompHeaderAccessor.create(StompCommand.CONNECT);
        noAuth.setSessionAttributes(new HashMap<>());
        assertThatThrownBy(() -> interceptor.preSend(msg(noAuth), channel))
                .isInstanceOf(AccessDeniedException.class);

        StompHeaderAccessor badAuth = StompHeaderAccessor.create(StompCommand.CONNECT);
        badAuth.setSessionAttributes(new HashMap<>());
        badAuth.addNativeHeader("Authorization", "Bearer invalid.jwt.token");
        assertThatThrownBy(() -> interceptor.preSend(msg(badAuth), channel))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void rejectsCrossUserSubscriptionsAcrossCustomerHotelRiderAndAdminTopics() {
        var customerASession = connectAs(customerA);
        var customerBSession = connectAs(customerB);
        var ownerASession = connectAs(ownerA);
        var ownerBSession = connectAs(ownerB);
        var riderASession = connectAs(riderA);
        var riderBSession = connectAs(riderB);
        var adminSession = connectAs(adminUser);

        // Authorized own subscriptions succeed
        assertThat(subscribe(customerASession, "/topic/orders/" + orderA.getId())).isNotNull();
        assertThat(subscribe(customerASession, "/topic/orders/" + orderA.getId() + "/location")).isNotNull();
        assertThat(subscribe(ownerASession, "/topic/hotel/" + vendorA.getId() + "/orders")).isNotNull();
        assertThat(subscribe(riderASession, "/topic/rider/" + partnerA.getId() + "/offers")).isNotNull();
        assertThat(subscribe(riderASession, "/topic/orders/" + orderA.getId() + "/location")).isNotNull();
        assertThat(subscribe(adminSession, "/topic/admin/alerts")).isNotNull();

        // Cross-customer order & location subscriptions rejected
        assertThatThrownBy(() -> subscribe(customerBSession, "/topic/orders/" + orderA.getId()))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> subscribe(customerBSession, "/topic/orders/" + orderA.getId() + "/location"))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> subscribe(customerBSession, "/topic/customer/" + customerA.getId() + "/orders"))
                .isInstanceOf(AccessDeniedException.class);

        // Cross-hotel subscriptions rejected
        assertThatThrownBy(() -> subscribe(ownerBSession, "/topic/hotel/" + vendorA.getId() + "/orders"))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> subscribe(ownerBSession, "/topic/orders/" + orderA.getId()))
                .isInstanceOf(AccessDeniedException.class);

        // Cross-rider subscriptions rejected
        assertThatThrownBy(() -> subscribe(riderBSession, "/topic/rider/" + partnerA.getId() + "/offers"))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> subscribe(riderBSession, "/topic/orders/" + orderA.getId() + "/location"))
                .isInstanceOf(AccessDeniedException.class);

        // Non-admin subscribing to admin topic rejected
        assertThatThrownBy(() -> subscribe(customerASession, "/topic/admin/orders"))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void rejectsSubscriptionAfterLongLivedSocketTokenExpires() {
        Map<String, Object> sessionAttrs = new HashMap<>();
        var conn = connectAs(customerA, sessionAttrs);
        assertThat(subscribe(conn, sessionAttrs, "/topic/orders/" + orderA.getId())).isNotNull();

        // Advance clock past access token TTL (900s) -> socket rejects subsequent SUBSCRIBE
        clock.advance(Duration.ofSeconds(905));

        assertThatThrownBy(() -> subscribe(conn, sessionAttrs, "/topic/customer/" + customerA.getId() + "/orders"))
                .isInstanceOf(AccessDeniedException.class)
                .hasMessageContaining("JWT_EXPIRED");
    }

    private StompHeaderAccessor connectAs(User user) {
        return connectAs(user, new HashMap<>());
    }

    private StompHeaderAccessor connectAs(User user, Map<String, Object> sessionAttrs) {
        StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.CONNECT);
        accessor.setSessionAttributes(sessionAttrs);
        accessor.addNativeHeader("Authorization", "Bearer " + jwtService.generateAccessToken(user));
        interceptor.preSend(msg(accessor), channel);
        return accessor;
    }

    private Message<?> subscribe(StompHeaderAccessor connected, String destination) {
        return subscribe(connected, new HashMap<>(connected.getSessionAttributes()), destination);
    }

    private Message<?> subscribe(
            StompHeaderAccessor connected,
            Map<String, Object> sessionAttrs,
            String destination) {
        StompHeaderAccessor sub = StompHeaderAccessor.create(StompCommand.SUBSCRIBE);
        sub.setUser(connected.getUser());
        sub.setSessionAttributes(sessionAttrs);
        sub.setDestination(destination);
        sub.setSubscriptionId("sub-1");
        return interceptor.preSend(msg(sub), channel);
    }

    private Message<?> msg(StompHeaderAccessor accessor) {
        accessor.setLeaveMutable(true);
        return MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());
    }

    private User makeUser(String phone, String name, UserRole role) {
        User u = new User();
        u.setId(UUID.randomUUID());
        u.setPhone(phone);
        u.setName(name);
        u.setRole(role);
        u.setLanguage("en");
        u.setActive(true);
        when(userRepository.findById(u.getId())).thenReturn(Optional.of(u));
        return u;
    }
}
