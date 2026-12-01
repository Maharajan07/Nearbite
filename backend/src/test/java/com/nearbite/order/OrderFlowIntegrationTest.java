package com.nearbite.order;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nearbite.AbstractIntegrationTest;
import com.nearbite.auth.JwtService;
import com.nearbite.menu.MenuCategory;
import com.nearbite.menu.MenuCategoryRepository;
import com.nearbite.menu.MenuItem;
import com.nearbite.menu.MenuItemRepository;
import com.nearbite.user.AddressRepository;
import com.nearbite.user.User;
import com.nearbite.user.UserRepository;
import com.nearbite.user.UserRole;
import com.nearbite.vendor.ApprovalStatus;
import com.nearbite.vendor.Vendor;
import com.nearbite.vendor.VendorRepository;
import com.nearbite.vendor.VendorType;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
class OrderFlowIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private AddressRepository addressRepository;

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
    private OrderStateMachine stateMachine;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private StringRedisTemplate redisTemplate;

    private User customer;
    private User rateLimitCustomer;
    private User hotelOwner;
    private Vendor vendor;
    private MenuItem dosaItem;
    private MenuItem coffeeItem;

    @BeforeEach
    void setUp() {
        historyRepository.deleteAll();
        orderItemRepository.deleteAll();
        orderRepository.deleteAll();
        addressRepository.deleteAll();
        menuItemRepository.deleteAll();
        categoryRepository.deleteAll();
        vendorRepository.deleteAll();

        customer = ensureUser("+919811110001", "Order Customer", UserRole.CUSTOMER);
        rateLimitCustomer = ensureUser("+919811110002", "Rate Customer", UserRole.CUSTOMER);
        hotelOwner = ensureUser("+919811110003", "Hotel Owner", UserRole.HOTEL_OWNER);
        redisTemplate.delete("order:rl:user:" + customer.getId());
        redisTemplate.delete("order:rl:user:" + rateLimitCustomer.getId());

        // Hotel positioned north of Chennai center (~4.25 km north of 13.0418, 80.2341)
        Vendor v = new Vendor();
        v.setOwnerUserId(hotelOwner.getId());
        v.setVendorType(VendorType.FOOD);
        v.setName("Annapoorna Express");
        v.setPhone(hotelOwner.getPhone());
        v.setAddressText("North Chennai");
        v.setLat(13.0800);
        v.setLng(80.2341);
        v.setStatus(ApprovalStatus.APPROVED);
        v.setOpen(true);
        v.setAvgPrepMinutes(20);
        v.setMinOrderAmount(10000);
        vendor = vendorRepository.saveAndFlush(v);

        MenuCategory cat = new MenuCategory();
        cat.setVendorId(vendor.getId());
        cat.setName("Tiffin");
        cat.setSortOrder(1);
        cat = categoryRepository.saveAndFlush(cat);

        MenuItem item1 = new MenuItem();
        item1.setVendorId(vendor.getId());
        item1.setCategoryId(cat.getId());
        item1.setName("Ghee Roast");
        item1.setPricePaise(12000);
        item1.setVeg(true);
        item1.setAvailable(true);
        item1.setSortOrder(1);
        dosaItem = menuItemRepository.saveAndFlush(item1);

        MenuItem item2 = new MenuItem();
        item2.setVendorId(vendor.getId());
        item2.setCategoryId(cat.getId());
        item2.setName("Filter Coffee");
        item2.setPricePaise(4000);
        item2.setVeg(true);
        item2.setAvailable(true);
        item2.setSortOrder(2);
        coffeeItem = menuItemRepository.saveAndFlush(item2);
    }

    @Test
    void placesOrderRecomputesServerPricesAndSnapshotsAgainstSubsequentMenuEdits() throws Exception {
        String token = jwtService.generateAccessToken(customer);

        // Point ~3.5 km north of hotel -> delivery fee = 2000 + round(1.5 * 800) = 3200 paise
        Map<String, Object> address = Map.of(
                "label", "Home",
                "lat", 13.1115,
                "lng", 80.2341,
                "landmarkText", "Near Temple Arch",
                "fullText", "12 Temple Street");

        MvcResult placeRes = mockMvc.perform(post("/api/v1/orders")
                        .header("Authorization", "Bearer " + token)
                        .header("Idempotency-Key", "idem-place-001")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "vendorId", vendor.getId(),
                                "address", address,
                                "paymentMethod", "COD",
                                "items", List.of(Map.of(
                                        "menuItemId", dosaItem.getId(),
                                        "quantity", 2,
                                        "expectedUnitPricePaise", 12000))))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.orderNumber").value(org.hamcrest.Matchers.matchesPattern("NB-\\d+")))
                .andExpect(jsonPath("$.deliveryCode").value(org.hamcrest.Matchers.matchesPattern("\\d{4}")))
                .andExpect(jsonPath("$.status").value("PLACED"))
                .andExpect(jsonPath("$.paymentMethod").value("COD"))
                .andExpect(jsonPath("$.subtotalPaise").value(24000))
                .andExpect(jsonPath("$.deliveryFeePaise").value(3200))
                .andExpect(jsonPath("$.totalPaise").value(27200))
                .andExpect(jsonPath("$.deliveryAddress.landmarkText").value("Near Temple Arch"))
                .andExpect(jsonPath("$.items[0].unitPricePaiseSnapshot").value(12000))
                .andReturn();

        String orderId = objectMapper.readTree(placeRes.getResponse().getContentAsString()).get("id").asText();

        // Update menu item price in DB after order placement -> existing order snapshot must stay 12000
        dosaItem.setPricePaise(15000);
        menuItemRepository.saveAndFlush(dosaItem);

        mockMvc.perform(get("/api/v1/orders/" + orderId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.subtotalPaise").value(24000))
                .andExpect(jsonPath("$.items[0].unitPricePaiseSnapshot").value(12000));
    }

    @Test
    void detectsStaleCartPricesAvailabilityAndClosedHotelWithUpdatedQuoteDetails() throws Exception {
        String token = jwtService.generateAccessToken(customer);
        Map<String, Object> address = Map.of(
                "label", "Home",
                "lat", 13.0810,
                "lng", 80.2341,
                "landmarkText", "Opp Library");

        // Stale expected price triggers 409 PRICE_OR_AVAILABILITY_CHANGED with updated quote details
        mockMvc.perform(post("/api/v1/orders")
                        .header("Authorization", "Bearer " + token)
                        .header("Idempotency-Key", "idem-stale-price")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "vendorId", vendor.getId(),
                                "address", address,
                                "paymentMethod", "COD",
                                "items", List.of(Map.of(
                                        "menuItemId", dosaItem.getId(),
                                        "quantity", 1,
                                        "expectedUnitPricePaise", 9000))))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("PRICE_OR_AVAILABILITY_CHANGED"))
                .andExpect(jsonPath("$.details.hasChanges").value(true))
                .andExpect(jsonPath("$.details.items[0].currentPricePaise").value(12000))
                .andExpect(jsonPath("$.details.items[0].priceChanged").value(true));

        // Unavailable item triggers 409
        coffeeItem.setAvailable(false);
        menuItemRepository.saveAndFlush(coffeeItem);
        mockMvc.perform(post("/api/v1/orders")
                        .header("Authorization", "Bearer " + token)
                        .header("Idempotency-Key", "idem-unavail")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "vendorId", vendor.getId(),
                                "address", address,
                                "paymentMethod", "COD",
                                "items", List.of(
                                        Map.of("menuItemId", dosaItem.getId(), "quantity", 1, "expectedUnitPricePaise", 12000),
                                        Map.of("menuItemId", coffeeItem.getId(), "quantity", 1, "expectedUnitPricePaise", 4000))))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("PRICE_OR_AVAILABILITY_CHANGED"))
                .andExpect(jsonPath("$.details.items[1].available").value(false));

        // Closed hotel triggers 409 HOTEL_CLOSED
        vendor.setOpen(false);
        vendorRepository.saveAndFlush(vendor);
        mockMvc.perform(post("/api/v1/orders")
                        .header("Authorization", "Bearer " + token)
                        .header("Idempotency-Key", "idem-closed")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "vendorId", vendor.getId(),
                                "address", address,
                                "paymentMethod", "COD",
                                "items", List.of(Map.of(
                                        "menuItemId", dosaItem.getId(),
                                        "quantity", 1,
                                        "expectedUnitPricePaise", 12000))))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("HOTEL_CLOSED"))
                .andExpect(jsonPath("$.details.hotelOpen").value(false));
    }

    @Test
    void validatesRadiusFromHotelCoordinatesNotCenterAndMinimumOrder() throws Exception {
        String token = jwtService.generateAccessToken(customer);

        // 1) (13.1250, 80.2341) is ~5.0 km from hotel (13.0800), even though >9.2 km from center (13.0418) -> ALLOWED
        mockMvc.perform(post("/api/v1/orders")
                        .header("Authorization", "Bearer " + token)
                        .header("Idempotency-Key", "idem-north-ok")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "vendorId", vendor.getId(),
                                "address", Map.of(
                                        "label", "North Pin",
                                        "lat", 13.1250,
                                        "lng", 80.2341,
                                        "landmarkText", "North Bus Stop"),
                                "paymentMethod", "COD",
                                "items", List.of(Map.of("menuItemId", dosaItem.getId(), "quantity", 1))))))
                .andExpect(status().isCreated());

        // 2) (13.0050, 80.2341) is only ~4.1 km from center (13.0418), BUT ~8.3 km from hotel (13.0800) -> OUTSIDE_DELIVERY_RADIUS
        mockMvc.perform(post("/api/v1/orders")
                        .header("Authorization", "Bearer " + token)
                        .header("Idempotency-Key", "idem-south-too-far")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "vendorId", vendor.getId(),
                                "address", Map.of(
                                        "label", "South Pin",
                                        "lat", 13.0050,
                                        "lng", 80.2341,
                                        "landmarkText", "South Corner"),
                                "paymentMethod", "COD",
                                "items", List.of(Map.of("menuItemId", dosaItem.getId(), "quantity", 1))))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("OUTSIDE_DELIVERY_RADIUS"));

        // 3) Below minOrderAmount (4000 < 10000 paise) -> MIN_ORDER_NOT_MET
        mockMvc.perform(post("/api/v1/orders")
                        .header("Authorization", "Bearer " + token)
                        .header("Idempotency-Key", "idem-min-order")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "vendorId", vendor.getId(),
                                "address", Map.of(
                                        "label", "Nearby",
                                        "lat", 13.0810,
                                        "lng", 80.2341,
                                        "landmarkText", "Near Gate"),
                                "paymentMethod", "COD",
                                "items", List.of(Map.of("menuItemId", coffeeItem.getId(), "quantity", 1))))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MIN_ORDER_NOT_MET"));
    }

    @Test
    void twoSimultaneousRequestsWithSameIdempotencyKeyCreateExactlyOneOrder() throws Exception {
        String token = jwtService.generateAccessToken(customer);
        String payload = objectMapper.writeValueAsString(Map.of(
                "vendorId", vendor.getId(),
                "address", Map.of(
                        "label", "Race Pin",
                        "lat", 13.0810,
                        "lng", 80.2341,
                        "landmarkText", "Main Street"),
                "paymentMethod", "COD",
                "items", List.of(Map.of("menuItemId", dosaItem.getId(), "quantity", 1))));
        String idemKey = "idem-concurrent-" + UUID.randomUUID();

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);

        try {
            var task = (java.util.concurrent.Callable<String>) () -> {
                ready.countDown();
                start.await();
                MvcResult res = mockMvc.perform(post("/api/v1/orders")
                                .header("Authorization", "Bearer " + token)
                                .header("Idempotency-Key", idemKey)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(payload))
                        .andExpect(status().isCreated())
                        .andReturn();
                return objectMapper.readTree(res.getResponse().getContentAsString()).get("id").asText();
            };

            Future<String> f1 = pool.submit(task);
            Future<String> f2 = pool.submit(task);
            ready.await();
            start.countDown();

            String id1 = f1.get();
            String id2 = f2.get();

            assertThat(id1).isEqualTo(id2);
            assertThat(orderRepository.count()).isEqualTo(1L);
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void customerCanCancelOnlyWhilePlacedAndReorderReturnsCurrentQuote() throws Exception {
        String token = jwtService.generateAccessToken(customer);
        String payload = objectMapper.writeValueAsString(Map.of(
                "vendorId", vendor.getId(),
                "address", Map.of(
                        "label", "Home",
                        "lat", 13.0810,
                        "lng", 80.2341,
                        "landmarkText", "Temple Road"),
                "paymentMethod", "COD",
                "items", List.of(Map.of("menuItemId", dosaItem.getId(), "quantity", 1))));

        MvcResult placedRes1 = mockMvc.perform(post("/api/v1/orders")
                        .header("Authorization", "Bearer " + token)
                        .header("Idempotency-Key", "idem-cancel-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isCreated())
                .andReturn();
        String orderId1 = objectMapper.readTree(placedRes1.getResponse().getContentAsString()).get("id").asText();

        // Customer cancels while PLACED -> succeeds
        mockMvc.perform(post("/api/v1/orders/" + orderId1 + "/cancel")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("reason", "Ordered by mistake"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.cancelledReason").value("Ordered by mistake"));

        // Second order transitions to ACCEPTED -> customer cancel must fail 403 ROLE_NOT_PERMITTED
        MvcResult placedRes2 = mockMvc.perform(post("/api/v1/orders")
                        .header("Authorization", "Bearer " + token)
                        .header("Idempotency-Key", "idem-cancel-2")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isCreated())
                .andReturn();
        UUID orderId2 = UUID.fromString(objectMapper.readTree(placedRes2.getResponse().getContentAsString()).get("id").asText());
        Order order2 = orderRepository.findById(orderId2).orElseThrow();
        stateMachine.transition(order2, OrderStatus.ACCEPTED, hotelOwner.getId(), UserRole.HOTEL_OWNER, vendor.getId(), "Accepted");

        mockMvc.perform(post("/api/v1/orders/" + orderId2 + "/cancel")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("reason", "Too late"))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ROLE_NOT_PERMITTED"));

        // Reorder preview detects updated price
        dosaItem.setPricePaise(13500);
        menuItemRepository.saveAndFlush(dosaItem);

        mockMvc.perform(post("/api/v1/orders/" + orderId1 + "/reorder")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.hasChanges").value(true))
                .andExpect(jsonPath("$.items[0].currentPricePaise").value(13500))
                .andExpect(jsonPath("$.items[0].priceChanged").value(true));
    }

    @Test
    void rateLimitsExcessiveOrderPlacementsPerCustomer() throws Exception {
        String token = jwtService.generateAccessToken(rateLimitCustomer);
        String payload = objectMapper.writeValueAsString(Map.of(
                "vendorId", vendor.getId(),
                "address", Map.of(
                        "label", "Home",
                        "lat", 13.0810,
                        "lng", 80.2341,
                        "landmarkText", "Rate Limit Lane"),
                "paymentMethod", "COD",
                "items", List.of(Map.of("menuItemId", dosaItem.getId(), "quantity", 1))));

        for (int i = 0; i < 10; i++) {
            mockMvc.perform(post("/api/v1/orders")
                            .header("Authorization", "Bearer " + token)
                            .header("Idempotency-Key", "idem-rl-" + i)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(payload))
                    .andExpect(status().isCreated());
        }

        mockMvc.perform(post("/api/v1/orders")
                        .header("Authorization", "Bearer " + token)
                        .header("Idempotency-Key", "idem-rl-11")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"))
                .andExpect(jsonPath("$.code").value("ORDER_RATE_LIMITED"));
    }

    @Test
    void customerCannotReadCancelReorderOrFetchDeliveryCodeOfAnotherCustomersOrder() throws Exception {
        String tokenA = jwtService.generateAccessToken(customer);
        String tokenB = jwtService.generateAccessToken(rateLimitCustomer);

        MvcResult placeRes = mockMvc.perform(post("/api/v1/orders")
                        .header("Authorization", "Bearer " + tokenB)
                        .header("Idempotency-Key", "idem-owner-b-only")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "vendorId", vendor.getId(),
                                "address", Map.of(
                                        "label", "Customer B Home",
                                        "lat", 13.0810,
                                        "lng", 80.2341,
                                        "landmarkText", "Private Street"),
                                "paymentMethod", "COD",
                                "items", List.of(Map.of("menuItemId", dosaItem.getId(), "quantity", 1))))))
                .andExpect(status().isCreated())
                .andReturn();

        JsonNode orderB = objectMapper.readTree(placeRes.getResponse().getContentAsString());
        String orderBId = orderB.get("id").asText();
        String deliveryCodeB = orderB.get("deliveryCode").asText();

        // Customer A cannot read Customer B's order (or its deliveryCode)
        MvcResult forbiddenGet = mockMvc.perform(get("/api/v1/orders/" + orderBId)
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("OWNERSHIP_VIOLATION"))
                .andReturn();
        assertThat(forbiddenGet.getResponse().getContentAsString()).doesNotContain(deliveryCodeB);

        // Customer A's order list never includes Customer B's order or deliveryCode
        MvcResult listRes = mockMvc.perform(get("/api/v1/orders")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(listRes.getResponse().getContentAsString()).doesNotContain(orderBId);
        assertThat(listRes.getResponse().getContentAsString()).doesNotContain(deliveryCodeB);

        // Customer A cannot cancel Customer B's order
        mockMvc.perform(post("/api/v1/orders/" + orderBId + "/cancel")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("reason", "Unauthorized"))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("OWNERSHIP_VIOLATION"));

        // Customer A cannot reorder Customer B's order
        mockMvc.perform(post("/api/v1/orders/" + orderBId + "/reorder")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("OWNERSHIP_VIOLATION"));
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
