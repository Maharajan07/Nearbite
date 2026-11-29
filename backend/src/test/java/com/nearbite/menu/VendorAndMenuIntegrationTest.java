package com.nearbite.menu;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nearbite.AbstractIntegrationTest;
import com.nearbite.auth.JwtService;
import com.nearbite.user.User;
import com.nearbite.user.UserRepository;
import com.nearbite.user.UserRole;
import com.nearbite.vendor.ApprovalStatus;
import com.nearbite.vendor.Vendor;
import com.nearbite.vendor.VendorRepository;
import com.nearbite.vendor.VendorType;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
class VendorAndMenuIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private VendorRepository vendorRepository;

    @Autowired
    private MenuCategoryRepository categoryRepository;

    @Autowired
    private MenuItemRepository itemRepository;

    @Autowired
    private JwtService jwtService;

    private User ownerA;
    private User ownerB;
    private Vendor vendorA;
    private Vendor vendorB;
    private Vendor pendingVendor;
    private Vendor closedVendor;

    @BeforeEach
    void setupFixtures() {
        itemRepository.deleteAll();
        categoryRepository.deleteAll();
        vendorRepository.deleteAll();

        ownerA = createOwner("+919800000001", "Owner A");
        ownerB = createOwner("+919800000002", "Owner B");
        User ownerPending = createOwner("+919800000003", "Owner Pending");
        User ownerClosed = createOwner("+919800000004", "Owner Closed");

        vendorA = createVendor(ownerA, "Hotel Alpha", 13.0420, 80.2345, ApprovalStatus.APPROVED, true);
        vendorB = createVendor(ownerB, "Hotel Beta", 13.0520, 80.2445, ApprovalStatus.APPROVED, true);
        pendingVendor = createVendor(ownerPending, "Pending Grill", 13.0419, 80.2342, ApprovalStatus.PENDING, true);
        closedVendor = createVendor(ownerClosed, "Closed Mess", 13.0419, 80.2342, ApprovalStatus.APPROVED, false);
    }

    @Test
    void customerSeesOnlyApprovedAndOpenHotelsSortedByDistance() throws Exception {
        mockMvc.perform(get("/api/v1/hotels")
                        .param("lat", "13.0418")
                        .param("lng", "80.2341"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].name", hasItem("Hotel Alpha")))
                .andExpect(jsonPath("$[*].name", hasItem("Hotel Beta")))
                .andExpect(jsonPath("$[*].name", not(hasItem("Pending Grill"))))
                .andExpect(jsonPath("$[*].name", not(hasItem("Closed Mess"))))
                .andExpect(jsonPath("$[0].name").value("Hotel Alpha"));

        // Closed or pending hotel detail returns 404
        mockMvc.perform(get("/api/v1/hotels/" + pendingVendor.getId()))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/hotels/" + closedVendor.getId()))
                .andExpect(status().isNotFound());
    }

    @Test
    void hotelOwnerCanOnlyEditOwnVendorMenuAndReceivesForbiddenForOthers() throws Exception {
        String tokenA = jwtService.generateAccessToken(ownerA);
        String tokenB = jwtService.generateAccessToken(ownerB);

        // Owner A creates category & item
        MvcResult catRes = mockMvc.perform(post("/api/v1/hotel/me/categories")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("name", "Tiffin", "sortOrder", 1))))
                .andExpect(status().isCreated())
                .andReturn();
        String categoryIdA = objectMapper.readTree(catRes.getResponse().getContentAsString()).get("id").asText();

        MvcResult itemRes = mockMvc.perform(post("/api/v1/hotel/me/items")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "categoryId", categoryIdA,
                                "name", "<b>Ghee Dosa</b>",
                                "description", "Crisp roast",
                                "pricePaise", 9500,
                                "isVeg", true,
                                "isAvailable", true,
                                "sortOrder", 1))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("Ghee Dosa"))
                .andReturn();
        String itemIdA = objectMapper.readTree(itemRes.getResponse().getContentAsString()).get("id").asText();

        // Owner B cannot update Owner A's category
        mockMvc.perform(put("/api/v1/hotel/me/categories/" + categoryIdA)
                        .header("Authorization", "Bearer " + tokenB)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("name", "Hijacked", "sortOrder", 1))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("OWNERSHIP_VIOLATION"));

        // Owner B cannot create item inside Owner A's category
        mockMvc.perform(post("/api/v1/hotel/me/items")
                        .header("Authorization", "Bearer " + tokenB)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "categoryId", categoryIdA,
                                "name", "Hijack Item",
                                "pricePaise", 5000,
                                "isVeg", true,
                                "isAvailable", true,
                                "sortOrder", 1))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("OWNERSHIP_VIOLATION"));

        // Owner B cannot toggle or delete Owner A's item
        mockMvc.perform(patch("/api/v1/hotel/me/items/" + itemIdA + "/availability")
                        .header("Authorization", "Bearer " + tokenB)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("isAvailable", false))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("OWNERSHIP_VIOLATION"));

        mockMvc.perform(delete("/api/v1/hotel/me/items/" + itemIdA)
                        .header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isForbidden());

        // Owner A toggles their own item off -> succeeds
        mockMvc.perform(patch("/api/v1/hotel/me/items/" + itemIdA + "/availability")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("isAvailable", false))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isAvailable").value(false));
    }

    @Test
    void imageUploadConvertsToWebpAndRejectsMaliciousPayload() throws Exception {
        String tokenA = jwtService.generateAccessToken(ownerA);

        BufferedImage img = new BufferedImage(100, 100, BufferedImage.TYPE_INT_RGB);
        ByteArrayOutputStream png = new ByteArrayOutputStream();
        ImageIO.write(img, "png", png);

        MockMultipartFile validFile = new MockMultipartFile(
                "file", "../../evil-name.png", "image/png", png.toByteArray());

        MvcResult uploadRes = mockMvc.perform(multipart("/api/v1/hotel/me/images")
                        .file(validFile)
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.blurDataUrl").isNotEmpty())
                .andReturn();

        JsonNode json = objectMapper.readTree(uploadRes.getResponse().getContentAsString());
        String url = json.get("url").asText();

        mockMvc.perform(get(url))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("Content-Type", "image/webp"));

        MockMultipartFile badFile = new MockMultipartFile(
                "file", "fake.png", "image/png", "<html>not an image</html>".getBytes(StandardCharsets.UTF_8));
        mockMvc.perform(multipart("/api/v1/hotel/me/images")
                        .file(badFile)
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("UNSUPPORTED_IMAGE_TYPE"));
    }

    private User createOwner(String phone, String name) {
        return userRepository.findByPhone(phone).orElseGet(() -> {
            User u = new User();
            u.setPhone(phone);
            u.setName(name);
            u.setRole(UserRole.HOTEL_OWNER);
            u.setLanguage("en");
            u.setActive(true);
            return userRepository.saveAndFlush(u);
        });
    }

    private Vendor createVendor(
            User owner,
            String name,
            double lat,
            double lng,
            ApprovalStatus status,
            boolean isOpen) {
        Vendor v = new Vendor();
        v.setOwnerUserId(owner.getId());
        v.setVendorType(VendorType.FOOD);
        v.setName(name);
        v.setPhone(owner.getPhone());
        v.setAddressText("T. Nagar, Chennai");
        v.setLat(lat);
        v.setLng(lng);
        v.setStatus(status);
        v.setOpen(isOpen);
        v.setAvgPrepMinutes(20);
        v.setMinOrderAmount(10000);
        return vendorRepository.saveAndFlush(v);
    }
}
