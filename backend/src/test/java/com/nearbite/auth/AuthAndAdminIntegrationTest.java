package com.nearbite.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nearbite.AbstractIntegrationTest;
import com.nearbite.common.seed.DevSeedDataRunner;
import com.nearbite.vendor.ApprovalStatus;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest(properties = {
        "nearbite.auth.otp-phone-cooldown-seconds=0",
        "nearbite.auth.otp-phone-max-requests=3"
})
@AutoConfigureMockMvc
class AuthAndAdminIntegrationTest extends AbstractIntegrationTest {

    @TestConfiguration
    static class CapturingSmsConfig {
        static final Map<String, String> LAST_OTP_BY_PHONE = new ConcurrentHashMap<>();

        @Bean
        @Primary
        SmsProvider capturingSmsProvider() {
            return LAST_OTP_BY_PHONE::put;
        }
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private RefreshTokenRepository refreshTokenRepository;

    @Autowired
    private StringRedisTemplate redisTemplate;

    @Autowired
    private ApplicationContext applicationContext;

    @BeforeEach
    void clearRedisKeys() {
        var keys = redisTemplate.keys("otp:*");
        if (keys != null && !keys.isEmpty()) {
            redisTemplate.delete(keys);
        }
        CapturingSmsConfig.LAST_OTP_BY_PHONE.clear();
    }

    @Test
    void devSeedRunnerIsNotActiveOutsideDevProfile() {
        assertThat(applicationContext.getBeansOfType(DevSeedDataRunner.class)).isEmpty();
    }

    @Test
    void customerOtpLoginRefreshRotationAndReuseDetection() throws Exception {
        String phone = "+919876500001";

        // 1. Request OTP
        mockMvc.perform(post("/api/v1/auth/otp/request")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("phone", phone))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.expiresInSeconds").value(300));

        String otp = CapturingSmsConfig.LAST_OTP_BY_PHONE.get(phone);
        assertThat(otp).matches("^\\d{6}$");

        // 2. Verify OTP -> issues JWT + hashed refresh token
        MvcResult loginResult = mockMvc.perform(post("/api/v1/auth/otp/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "phone", phone,
                                "otp", otp,
                                "name", "Ananya",
                                "language", "ta"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.refreshToken").isNotEmpty())
                .andExpect(jsonPath("$.user.role").value("CUSTOMER"))
                .andReturn();

        JsonNode loginJson = objectMapper.readTree(loginResult.getResponse().getContentAsString());
        String accessToken = loginJson.get("accessToken").asText();
        String refreshToken1 = loginJson.get("refreshToken").asText();

        // Stored hashed, never raw
        assertThat(refreshTokenRepository.findByTokenHash(refreshToken1)).isEmpty();
        assertThat(refreshTokenRepository.findByTokenHash(OtpService.sha256(refreshToken1))).isPresent();

        // 3. Authenticated /me succeeds; CUSTOMER cannot access admin endpoints (403)
        mockMvc.perform(get("/api/v1/auth/me")
                        .header("Authorization", "Bearer " + accessToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.phone").value(phone));

        mockMvc.perform(get("/api/v1/admin/approvals")
                        .header("Authorization", "Bearer " + accessToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));

        // 4. Refresh rotation issues refreshToken2
        MvcResult refreshResult = mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("refreshToken", refreshToken1))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.refreshToken").isNotEmpty())
                .andReturn();

        String refreshToken2 = objectMapper.readTree(refreshResult.getResponse().getContentAsString())
                .get("refreshToken").asText();
        assertThat(refreshToken2).isNotEqualTo(refreshToken1);

        // 5. Reuse detection: replaying refreshToken1 triggers TOKEN_REUSE_DETECTED and revokes entire family
        mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("refreshToken", refreshToken1))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("TOKEN_REUSE_DETECTED"));

        // 6. refreshToken2 (same family) must now also be revoked!
        mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("refreshToken", refreshToken2))))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void refreshTokenRotationExtendsSliding30DayExpiry() throws Exception {
        String phone = "+919876500099";
        mockMvc.perform(post("/api/v1/auth/otp/request")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("phone", phone))))
                .andExpect(status().isOk());

        MvcResult loginResult = mockMvc.perform(post("/api/v1/auth/otp/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "phone", phone,
                                "otp", CapturingSmsConfig.LAST_OTP_BY_PHONE.get(phone),
                                "name", "Sliding User"))))
                .andExpect(status().isOk())
                .andReturn();

        String refresh1 = objectMapper.readTree(loginResult.getResponse().getContentAsString())
                .get("refreshToken").asText();

        // Simulate 25 days elapsed so token only has 5 days left
        RefreshToken initialEntity = refreshTokenRepository.findByTokenHash(OtpService.sha256(refresh1)).orElseThrow();
        java.time.Instant fiveDaysLeft = java.time.Instant.now().plus(5, java.time.temporal.ChronoUnit.DAYS);
        initialEntity.setExpiresAt(fiveDaysLeft);
        refreshTokenRepository.saveAndFlush(initialEntity);

        MvcResult refreshResult = mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("refreshToken", refresh1))))
                .andExpect(status().isOk())
                .andReturn();

        String refresh2 = objectMapper.readTree(refreshResult.getResponse().getContentAsString())
                .get("refreshToken").asText();
        RefreshToken rotatedEntity = refreshTokenRepository.findByTokenHash(OtpService.sha256(refresh2)).orElseThrow();

        assertThat(rotatedEntity.getExpiresAt())
                .isAfter(java.time.Instant.now().plus(29, java.time.temporal.ChronoUnit.DAYS));
    }

    @Test
    void otpAttemptLimitAndRateLimitAreEnforced() throws Exception {
        String phone = "+919876500002";

        // 3 allowed OTP requests, 4th blocked with 429
        for (int i = 0; i < 3; i++) {
            mockMvc.perform(post("/api/v1/auth/otp/request")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of("phone", phone))))
                    .andExpect(status().isOk());
        }

        mockMvc.perform(post("/api/v1/auth/otp/request")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("phone", phone))))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value("RATE_LIMITED"));

        // 3 wrong OTP verification attempts lock out that OTP
        for (int i = 0; i < 2; i++) {
            mockMvc.perform(post("/api/v1/auth/otp/verify")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of("phone", phone, "otp", "000000"))))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.code").value("INVALID_OTP"));
        }

        mockMvc.perform(post("/api/v1/auth/otp/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("phone", phone, "otp", "000000"))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("OTP_ATTEMPTS_EXCEEDED"));
    }

    @Test
    void hotelAndRiderRegisterPendingAndSeededAdminApprovesThem() throws Exception {
        // Register Hotel Owner -> PENDING
        String hotelPhone = "+919876500003";
        mockMvc.perform(post("/api/v1/auth/otp/request")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("phone", hotelPhone))))
                .andExpect(status().isOk());

        MvcResult hotelReg = mockMvc.perform(post("/api/v1/auth/otp/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "phone", hotelPhone,
                                "otp", CapturingSmsConfig.LAST_OTP_BY_PHONE.get(hotelPhone),
                                "name", "Surya Owner",
                                "role", "HOTEL_OWNER",
                                "hotelName", "Surya Mess",
                                "hotelAddress", "12 Bazaar Road"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.vendorStatus").value("PENDING"))
                .andReturn();
        String vendorId = objectMapper.readTree(hotelReg.getResponse().getContentAsString())
                .get("user").get("vendorId").asText();

        // Register Delivery Partner -> PENDING
        String riderPhone = "+919876500004";
        mockMvc.perform(post("/api/v1/auth/otp/request")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("phone", riderPhone))))
                .andExpect(status().isOk());

        MvcResult riderReg = mockMvc.perform(post("/api/v1/auth/otp/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "phone", riderPhone,
                                "otp", CapturingSmsConfig.LAST_OTP_BY_PHONE.get(riderPhone),
                                "name", "Ravi Rider",
                                "role", "DELIVERY_PARTNER",
                                "vehicleType", "BIKE",
                                "vehicleNumber", "TN09XY9999"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.deliveryPartnerStatus").value("PENDING"))
                .andReturn();
        String riderId = objectMapper.readTree(riderReg.getResponse().getContentAsString())
                .get("user").get("deliveryPartnerId").asText();

        // Seeded Admin logs in via OTP
        String adminPhone = "+919999999999";
        mockMvc.perform(post("/api/v1/auth/otp/request")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("phone", adminPhone))))
                .andExpect(status().isOk());

        MvcResult adminLogin = mockMvc.perform(post("/api/v1/auth/otp/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "phone", adminPhone,
                                "otp", CapturingSmsConfig.LAST_OTP_BY_PHONE.get(adminPhone)))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.role").value("ADMIN"))
                .andReturn();
        String adminJwt = objectMapper.readTree(adminLogin.getResponse().getContentAsString())
                .get("accessToken").asText();

        // Admin views PENDING approvals
        mockMvc.perform(get("/api/v1/admin/approvals")
                        .param("status", ApprovalStatus.PENDING.name())
                        .header("Authorization", "Bearer " + adminJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.vendors[?(@.id == '" + vendorId + "')].status").value("PENDING"))
                .andExpect(jsonPath("$.riders[?(@.id == '" + riderId + "')].status").value("PENDING"));

        // Admin approves both
        mockMvc.perform(post("/api/v1/admin/vendors/" + vendorId + "/approve")
                        .header("Authorization", "Bearer " + adminJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"));

        mockMvc.perform(post("/api/v1/admin/riders/" + riderId + "/approve")
                        .header("Authorization", "Bearer " + adminJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"));
    }
}
