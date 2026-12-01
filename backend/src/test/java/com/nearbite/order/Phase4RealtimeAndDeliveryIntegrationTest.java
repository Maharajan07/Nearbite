package com.nearbite.order;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nearbite.AbstractIntegrationTest;
import com.nearbite.auth.JwtService;
import com.nearbite.delivery.Delivery;
import com.nearbite.delivery.DeliveryPartner;
import com.nearbite.delivery.DeliveryPartnerRepository;
import com.nearbite.delivery.DeliveryRepository;
import com.nearbite.delivery.DeliveryStatus;
import com.nearbite.menu.MenuCategory;
import com.nearbite.menu.MenuCategoryRepository;
import com.nearbite.menu.MenuItem;
import com.nearbite.menu.MenuItemRepository;
import com.nearbite.notification.AdminAlertRepository;
import com.nearbite.notification.AdminAlertType;
import com.nearbite.user.User;
import com.nearbite.user.UserRepository;
import com.nearbite.user.UserRole;
import com.nearbite.vendor.ApprovalStatus;
import com.nearbite.vendor.Vendor;
import com.nearbite.vendor.VendorRepository;
import com.nearbite.vendor.VendorType;
import java.lang.reflect.Type;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.MediaType;
import org.springframework.messaging.converter.MappingJackson2MessageConverter;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompFrameHandler;
import org.springframework.messaging.simp.stomp.StompHeaders;
import org.springframework.messaging.simp.stomp.StompSession;
import org.springframework.messaging.simp.stomp.StompSessionHandlerAdapter;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.web.socket.WebSocketHttpHeaders;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.messaging.WebSocketStompClient;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
class Phase4RealtimeAndDeliveryIntegrationTest extends AbstractIntegrationTest {

    @LocalServerPort
    private int port;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private VendorRepository vendorRepository;

    @Autowired
    private MenuCategoryRepository categoryRepository;

    @Autowired
    private MenuItemRepository menuItemRepository;

    @Autowired
    private OrderRepository orderRepository;

    @Autowired
    private OrderItemRepository orderItemRepository;

    @Autowired
    private OrderStatusHistoryRepository historyRepository;

    @Autowired
    private DeliveryPartnerRepository partnerRepository;

    @Autowired
    private DeliveryRepository deliveryRepository;

    @Autowired
    private AdminAlertRepository alertRepository;

    @Autowired
    private StringRedisTemplate redisTemplate;

    private User customer;
    private User otherCustomer;
    private User hotelOwner;
    private User admin;
    private Vendor vendor;
    private MenuItem dosaItem;
    private List<User> raceRiderUsers;
    private List<DeliveryPartner> racePartners;
    private DeliveryPartner farRider;

    @BeforeEach
    void setUp() {
        alertRepository.deleteAll();
        deliveryRepository.deleteAll();
        historyRepository.deleteAll();
        orderItemRepository.deleteAll();
        orderRepository.deleteAll();
        menuItemRepository.deleteAll();
        categoryRepository.deleteAll();
        vendorRepository.deleteAll();
        partnerRepository.deleteAll();

        customer = ensureUser("+919822220001", "Cust One", UserRole.CUSTOMER);
        otherCustomer = ensureUser("+919822220002", "Cust Two", UserRole.CUSTOMER);
        hotelOwner = ensureUser("+919822220003", "Hotel Owner", UserRole.HOTEL_OWNER);
        admin = ensureUser("+919999999999", "Admin", UserRole.ADMIN);

        redisTemplate.delete("order:rl:user:" + customer.getId());

        Vendor v = new Vendor();
        v.setOwnerUserId(hotelOwner.getId());
        v.setVendorType(VendorType.FOOD);
        v.setName("Karpagam Express");
        v.setPhone(hotelOwner.getPhone());
        v.setAddressText("T. Nagar");
        v.setLat(13.0418);
        v.setLng(80.2341);
        v.setStatus(ApprovalStatus.APPROVED);
        v.setOpen(true);
        v.setAvgPrepMinutes(15);
        v.setMinOrderAmount(10000);
        vendor = vendorRepository.saveAndFlush(v);

        MenuCategory cat = new MenuCategory();
        cat.setVendorId(vendor.getId());
        cat.setName("Tiffin");
        cat.setSortOrder(1);
        cat = categoryRepository.saveAndFlush(cat);

        MenuItem item = new MenuItem();
        item.setVendorId(vendor.getId());
        item.setCategoryId(cat.getId());
        item.setName("Pongal");
        item.setPricePaise(12000);
        item.setVeg(true);
        item.setAvailable(true);
        item.setSortOrder(1);
        dosaItem = menuItemRepository.saveAndFlush(item);

        // Create 10 online approved riders near hotel + 1 far online rider (> 25 km away)
        raceRiderUsers = new ArrayList<>();
        racePartners = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            User ru = ensureUser("+9198222300" + String.format("%02d", i), "Rider " + i, UserRole.DELIVERY_PARTNER);
            DeliveryPartner p = new DeliveryPartner();
            p.setUserId(ru.getId());
            p.setVehicleType("BIKE");
            p.setVehicleNumber("TN09R" + i);
            p.setStatus(ApprovalStatus.APPROVED);
            p.setOnline(true);
            p.setLastLat(13.0420 + (i * 0.0005));
            p.setLastLng(80.2345);
            raceRiderUsers.add(ru);
            racePartners.add(partnerRepository.saveAndFlush(p));
        }

        User farUser = ensureUser("+919822230099", "Far Rider", UserRole.DELIVERY_PARTNER);
        DeliveryPartner far = new DeliveryPartner();
        far.setUserId(farUser.getId());
        far.setVehicleType("BIKE");
        far.setVehicleNumber("TN09FAR");
        far.setStatus(ApprovalStatus.APPROVED);
        far.setOnline(true);
        far.setLastLat(13.3000); // ~28.7 km away -> outside 7km radius
        far.setLastLng(80.2341);
        farRider = partnerRepository.saveAndFlush(far);
    }

    @Test
    void websocketAuthenticatesAuthorizesOwnQueueAndStreamsRealTimeStatusUpdates() throws Exception {
        JsonNode placed = placeCustomerOrder("idem-ws-1");
        UUID orderId = UUID.fromString(placed.get("id").asText());

        WebSocketStompClient stompClient = new WebSocketStompClient(new StandardWebSocketClient());
        stompClient.setMessageConverter(new MappingJackson2MessageConverter());
        String wsUrl = "ws://localhost:" + port + "/ws";

        // Customer A connects and subscribes to their own order topic
        StompHeaders custHeaders = new StompHeaders();
        custHeaders.add("Authorization", "Bearer " + jwtService.generateAccessToken(customer));
        BlockingQueue<Map<?, ?>> received = new LinkedBlockingQueue<>();

        StompSession custSession = stompClient.connectAsync(
                wsUrl, new WebSocketHttpHeaders(), custHeaders, new StompSessionHandlerAdapter() {})
                .get(5, TimeUnit.SECONDS);

        custSession.subscribe("/topic/orders/" + orderId, new StompFrameHandler() {
            @Override
            public Type getPayloadType(StompHeaders headers) {
                return Map.class;
            }

            @Override
            public void handleFrame(StompHeaders headers, Object payload) {
                if (payload instanceof Map<?, ?> map) {
                    received.offer(map);
                }
            }
        });

        // Customer B attempts cross-user STOMP subscription -> gets STOMP ERROR frame and disconnected
        StompHeaders otherHeaders = new StompHeaders();
        otherHeaders.add("Authorization", "Bearer " + jwtService.generateAccessToken(otherCustomer));
        CountDownLatch errorLatch = new CountDownLatch(1);
        StompSession otherSession = stompClient.connectAsync(
                wsUrl,
                new WebSocketHttpHeaders(),
                otherHeaders,
                new StompSessionHandlerAdapter() {
                    @Override
                    public void handleException(StompSession s, StompCommand cmd, StompHeaders h, byte[] p, Throwable ex) {
                        errorLatch.countDown();
                    }

                    @Override
                    public void handleTransportError(StompSession s, Throwable ex) {
                        errorLatch.countDown();
                    }
                })
                .get(5, TimeUnit.SECONDS);
        otherSession.subscribe("/topic/orders/" + orderId, new StompFrameHandler() {
            @Override
            public Type getPayloadType(StompHeaders headers) {
                return Map.class;
            }

            @Override
            public void handleFrame(StompHeaders headers, Object payload) {
            }
        });
        assertThat(errorLatch.await(3, TimeUnit.SECONDS)).isTrue();

        // Hotel accepts order via REST -> Customer A receives live ACCEPTED over WebSocket
        mockMvc.perform(post("/api/v1/hotel/me/orders/" + orderId + "/accept")
                        .header("Authorization", "Bearer " + jwtService.generateAccessToken(hotelOwner)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACCEPTED"));

        Map<?, ?> eventPayload = received.poll(5, TimeUnit.SECONDS);
        assertThat(eventPayload).isNotNull();
        assertThat(eventPayload.get("toStatus")).isEqualTo("ACCEPTED");

        custSession.disconnect();
    }

    @Test
    void tenSimultaneousRidersAcceptingSameReadyOrderResultInExactlyOneWinner() throws Exception {
        JsonNode placed = placeCustomerOrder("idem-race-10");
        UUID orderId = UUID.fromString(placed.get("id").asText());
        String ownerToken = jwtService.generateAccessToken(hotelOwner);

        mockMvc.perform(post("/api/v1/hotel/me/orders/" + orderId + "/accept")
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/hotel/me/orders/" + orderId + "/preparing")
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/hotel/me/orders/" + orderId + "/ready")
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isOk());

        // Far rider (> 7 km) sees zero offers; near rider sees offer WITHOUT full customer address/code
        User farRiderUser = userRepository.findById(farRider.getUserId()).orElseThrow();
        mockMvc.perform(get("/api/v1/rider/offers")
                        .header("Authorization", "Bearer " + jwtService.generateAccessToken(farRiderUser)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));

        MvcResult nearOffers = mockMvc.perform(get("/api/v1/rider/offers")
                        .header("Authorization", "Bearer " + jwtService.generateAccessToken(raceRiderUsers.getFirst())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].vendorName").value("Karpagam Express"))
                .andReturn();
        assertThat(nearOffers.getResponse().getContentAsString()).doesNotContain("Secret Landmark");
        assertThat(nearOffers.getResponse().getContentAsString()).doesNotContain(placed.get("deliveryCode").asText());

        // Launch 10 concurrent accept requests using row lock
        ExecutorService pool = Executors.newFixedThreadPool(10);
        CountDownLatch ready = new CountDownLatch(10);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Integer>> futures = new ArrayList<>();

        try {
            for (int i = 0; i < 10; i++) {
                String riderToken = jwtService.generateAccessToken(raceRiderUsers.get(i));
                Callable<Integer> task = () -> {
                    ready.countDown();
                    start.await();
                    return mockMvc.perform(post("/api/v1/rider/offers/" + orderId + "/accept")
                                    .header("Authorization", "Bearer " + riderToken))
                            .andReturn()
                            .getResponse()
                            .getStatus();
                };
                futures.add(pool.submit(task));
            }
            ready.await();
            start.countDown();

            int wins = 0;
            int conflicts = 0;
            for (Future<Integer> f : futures) {
                int code = f.get();
                if (code == 200) {
                    wins++;
                } else if (code == 409) {
                    conflicts++;
                }
            }
            assertThat(wins).isEqualTo(1);
            assertThat(conflicts).isEqualTo(9);

            Delivery finalDelivery = deliveryRepository.findByOrderId(orderId).orElseThrow();
            assertThat(finalDelivery.getStatus()).isEqualTo(DeliveryStatus.ASSIGNED);
            assertThat(finalDelivery.getPartnerId()).isNotNull();
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void enforcesDeliveryCodeLimitLocationJumpValidationAndCleanupAfterDelivery() throws Exception {
        JsonNode placed = placeCustomerOrder("idem-deliver-code");
        UUID orderId = UUID.fromString(placed.get("id").asText());
        String deliveryCode = placed.get("deliveryCode").asText();
        String ownerToken = jwtService.generateAccessToken(hotelOwner);
        String adminToken = jwtService.generateAccessToken(admin);

        // Hotel cannot read deliveryCode
        MvcResult hotelOrders = mockMvc.perform(get("/api/v1/hotel/me/orders")
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(hotelOrders.getResponse().getContentAsString()).doesNotContain(deliveryCode);

        mockMvc.perform(post("/api/v1/hotel/me/orders/" + orderId + "/accept")
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/hotel/me/orders/" + orderId + "/preparing")
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/hotel/me/orders/" + orderId + "/ready")
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isOk());

        User riderUser = raceRiderUsers.getFirst();
        String riderToken = jwtService.generateAccessToken(riderUser);

        mockMvc.perform(post("/api/v1/rider/offers/" + orderId + "/accept")
                        .header("Authorization", "Bearer " + riderToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.customerPhone").value(customer.getPhone()))
                .andExpect(jsonPath("$.deliveryAddress.landmarkText").value("Secret Landmark Gate"));

        mockMvc.perform(post("/api/v1/rider/deliveries/" + orderId + "/pickup")
                        .header("Authorization", "Bearer " + riderToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.orderStatus").value("PICKED_UP"));

        // Valid location batch is stored in Redis with TTL and visible on customer order
        Instant t0 = Instant.now();
        mockMvc.perform(post("/api/v1/rider/deliveries/" + orderId + "/location")
                        .header("Authorization", "Bearer " + riderToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("points", List.of(
                                Map.of("lat", 13.0422, "lng", 80.2342, "recordedAt", t0.minusSeconds(7).toString()),
                                Map.of("lat", 13.0425, "lng", 80.2344, "recordedAt", t0.toString()))))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lat").value(13.0425));

        assertThat(redisTemplate.opsForValue().get("rider:loc:order:" + orderId)).isNotNull();

        // Impossible teleport jump (~9 km in 3 seconds) is rejected 422
        mockMvc.perform(post("/api/v1/rider/deliveries/" + orderId + "/location")
                        .header("Authorization", "Bearer " + riderToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("points", List.of(
                                Map.of("lat", 13.1225, "lng", 80.2344, "recordedAt", t0.plusSeconds(3).toString()))))))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("IMPOSSIBLE_LOCATION_JUMP"));

        // Wrong delivery code 5 times -> locks order and alerts admin
        String wrongCode = deliveryCode.equals("9999") ? "8888" : "9999";
        for (int attempt = 1; attempt <= 4; attempt++) {
            mockMvc.perform(post("/api/v1/rider/deliveries/" + orderId + "/deliver")
                            .header("Authorization", "Bearer " + riderToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of("deliveryCode", wrongCode))))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("INVALID_DELIVERY_CODE"))
                    .andExpect(jsonPath("$.details.remainingAttempts").value(5 - attempt));
        }

        mockMvc.perform(post("/api/v1/rider/deliveries/" + orderId + "/deliver")
                        .header("Authorization", "Bearer " + riderToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("deliveryCode", wrongCode))))
                .andExpect(status().isLocked())
                .andExpect(jsonPath("$.code").value("DELIVERY_CODE_LOCKED"));

        assertThat(alertRepository.findByOrderIdAndAlertType(orderId, AdminAlertType.DELIVERY_CODE_LOCKED)).isPresent();

        // Even valid code is blocked while locked
        mockMvc.perform(post("/api/v1/rider/deliveries/" + orderId + "/deliver")
                        .header("Authorization", "Bearer " + riderToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("deliveryCode", deliveryCode))))
                .andExpect(status().isLocked());

        // Admin reassigns rider (unlocks delivery code) -> rider completes delivery with valid code
        DeliveryPartner rider2 = racePartners.get(1);
        String rider2Token = jwtService.generateAccessToken(raceRiderUsers.get(1));
        mockMvc.perform(post("/api/v1/admin/orders/" + orderId + "/assign-rider")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("partnerId", rider2.getId()))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.assignedRider.partnerId").value(rider2.getId().toString()));

        mockMvc.perform(post("/api/v1/rider/deliveries/" + orderId + "/deliver")
                        .header("Authorization", "Bearer " + rider2Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("deliveryCode", deliveryCode))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.orderStatus").value("DELIVERED"));

        // Active location deleted from Redis after delivery & further uploads stopped
        assertThat(redisTemplate.opsForValue().get("rider:loc:order:" + orderId)).isNull();
        mockMvc.perform(post("/api/v1/rider/deliveries/" + orderId + "/location")
                        .header("Authorization", "Bearer " + rider2Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("points", List.of(
                                Map.of("lat", 13.0430, "lng", 80.2345, "recordedAt", Instant.now().toString()))))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DELIVERY_NOT_ACTIVE"));
    }

    private JsonNode placeCustomerOrder(String idemKey) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/v1/orders")
                        .header("Authorization", "Bearer " + jwtService.generateAccessToken(customer))
                        .header("Idempotency-Key", idemKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "vendorId", vendor.getId(),
                                "address", Map.of(
                                        "label", "Home",
                                        "lat", 13.0450,
                                        "lng", 80.2360,
                                        "landmarkText", "Secret Landmark Gate",
                                        "fullText", "99 Private Street"),
                                "paymentMethod", "COD",
                                "items", List.of(Map.of("menuItemId", dosaItem.getId(), "quantity", 1))))))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString());
    }

    private User ensureUser(String phone, String name, UserRole role) {
        return userRepository.findByPhone(phone).orElseGet(() -> {
            User u = new User();
            u.setPhone(phone);
            u.setName(name);
            u.setRole(role);
            u.setLanguage("en");
            u.setActive(true);
            return userRepository.saveAndFlush(u);
        });
    }
}
