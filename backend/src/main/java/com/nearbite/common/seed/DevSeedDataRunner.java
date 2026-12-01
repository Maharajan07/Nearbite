package com.nearbite.common.seed;

import com.nearbite.delivery.DeliveryPartner;
import com.nearbite.delivery.DeliveryPartnerRepository;
import com.nearbite.user.User;
import com.nearbite.user.UserRepository;
import com.nearbite.user.UserRole;
import com.nearbite.vendor.ApprovalStatus;
import com.nearbite.vendor.Vendor;
import com.nearbite.vendor.VendorRepository;
import com.nearbite.vendor.VendorType;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Seeds realistic sample hotels, menus, riders, and customers.
 * Strictly restricted to the 'dev' profile so production/test environments stay clean.
 */
@Component
@Profile("dev")
@Order(2)
public class DevSeedDataRunner implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DevSeedDataRunner.class);

    private final UserRepository userRepository;
    private final VendorRepository vendorRepository;
    private final DeliveryPartnerRepository deliveryPartnerRepository;
    private final JdbcTemplate jdbcTemplate;
    private final SeedProperties props;

    public DevSeedDataRunner(
            UserRepository userRepository,
            VendorRepository vendorRepository,
            DeliveryPartnerRepository deliveryPartnerRepository,
            JdbcTemplate jdbcTemplate,
            SeedProperties props) {
        this.userRepository = userRepository;
        this.vendorRepository = vendorRepository;
        this.deliveryPartnerRepository = deliveryPartnerRepository;
        this.jdbcTemplate = jdbcTemplate;
        this.props = props;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (vendorRepository.count() > 0) {
            return;
        }

        double lat = props.centerLat();
        double lng = props.centerLng();

        // 2 Customers with landmark addresses
        User customer1 = upsertUser("+919000000101", "Karthik Sundaram", UserRole.CUSTOMER, "ta");
        User customer2 = upsertUser("+919000000102", "Priya Ramesh", UserRole.CUSTOMER, "en");
        seedAddress(customer1.getId(), "Home", lat + 0.004, lng - 0.003,
                "Opposite Pillaiyar Kovil arch, blue gate", "14, South Mada Street, T. Nagar", true);
        seedAddress(customer2.getId(), "Office", lat - 0.005, lng + 0.006,
                "Near Old Post Office bus stop, 2nd floor", "88, Usman Road, T. Nagar", true);

        // 4 Hotels (3 APPROVED + 1 PENDING for admin approval workflow)
        seedHotel(
                "+919000000201", "Senthil Kumar", "Annapoorna Mess & Tiffin",
                "Traditional South Indian tiffin, ghee roast, and filter coffee",
                lat + 0.003, lng + 0.002, "22, Pondy Bazaar, T. Nagar",
                ApprovalStatus.APPROVED, true, 15, 10000,
                List.of(
                        new MenuSeed("Morning Tiffin", 1, List.of(
                                new ItemSeed("Ghee Roast Dosa", "Crisp roast with cow ghee & 3 chutneys", 9500, true),
                                new ItemSeed("Mini Idli Sambar", "14 button idlis soaked in hot sambar", 7500, true),
                                new ItemSeed("Ven Pongal & Vada", "Pepper-cumin pongal with crispy medu vada", 8500, true)
                        )),
                        new MenuSeed("Beverages", 2, List.of(
                                new ItemSeed("Madras Filter Coffee", "Brass davara tumbler decoction coffee", 4000, true)
                        ))
                ));

        seedHotel(
                "+919000000202", "Muthu Vel", "Madurai Muniyandi Vilas",
                "Wood-fired biryani, parotta, and kari dosa",
                lat - 0.006, lng + 0.004, "51, Ranganathan Street, T. Nagar",
                ApprovalStatus.APPROVED, true, 25, 15000,
                List.of(
                        new MenuSeed("Biryani & Specials", 1, List.of(
                                new ItemSeed("Chicken Dum Biryani", "Seeraga samba biryani with raita & salna", 22000, false),
                                new ItemSeed("Bun Parotta (2 pcs)", "Flaky Madurai bun parotta with veg/chicken salna", 9000, false)
                        )),
                        new MenuSeed("Dosa Varieties", 2, List.of(
                                new ItemSeed("Mutton Kari Dosa", "Thick kal dosa topped with spiced minced mutton", 24000, false)
                        ))
                ));

        seedHotel(
                "+919000000203", "Lakshmi Narayanan", "Karpagam Bhavan Veg",
                "Pure vegetarian meals, tiffin, and sweets",
                lat + 0.008, lng - 0.007, "9, North Usman Road, T. Nagar",
                ApprovalStatus.APPROVED, true, 18, 8000,
                List.of(
                        new MenuSeed("Full Meals", 1, List.of(
                                new ItemSeed("South Indian Banana Leaf Meals", "Rice, sambar, rasam, kootu, poriyal, appalam & payasam", 16000, true),
                                new ItemSeed("Curd Rice & Pickle", "Tempered creamy curd rice with pomegranate", 8500, true)
                        ))
                ));

        seedHotel(
                "+919000000204", "Arjun Pandian", "Marina Grill & Shawarma",
                "Charcoal grilled chicken, wraps, and fresh juices",
                lat - 0.011, lng - 0.009, "104, Habibullah Road, T. Nagar",
                ApprovalStatus.PENDING, false, 22, 12000,
                List.of(
                        new MenuSeed("Grills", 1, List.of(
                                new ItemSeed("Classic Chicken Shawarma", "Khubz wrap with garlic toum and pickles", 13000, false)
                        ))
                ));

        // 2 Delivery Partners (1 APPROVED, 1 PENDING)
        seedRider("+919000000301", "Vignesh B", "BIKE", "TN09AB1234", ApprovalStatus.APPROVED, true, lat, lng);
        seedRider("+919000000302", "Surya M", "SCOOTER", "TN09CD5678", ApprovalStatus.PENDING, false, null, null);

        log.info("Seeded dev dataset: 4 hotels, 2 riders, 2 customers around ({}, {})", lat, lng);
    }

    private User upsertUser(String phone, String name, UserRole role, String language) {
        return userRepository.findByPhone(phone).orElseGet(() -> {
            User u = new User();
            u.setPhone(phone);
            u.setName(name);
            u.setRole(role);
            u.setLanguage(language);
            u.setActive(true);
            return userRepository.saveAndFlush(u);
        });
    }

    private void seedAddress(
            UUID userId,
            String label,
            double lat,
            double lng,
            String landmark,
            String fullText,
            boolean isDefault) {
        jdbcTemplate.update(
                """
                INSERT INTO addresses (id, user_id, label, lat, lng, landmark_text, full_text, is_default)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """,
                UUID.randomUUID(), userId, label, lat, lng, landmark, fullText, isDefault);
    }

    private void seedHotel(
            String phone,
            String ownerName,
            String hotelName,
            String description,
            double lat,
            double lng,
            String addressText,
            ApprovalStatus status,
            boolean isOpen,
            int prepMinutes,
            int minOrderPaise,
            List<MenuSeed> categories) {
        User owner = upsertUser(phone, ownerName, UserRole.HOTEL_OWNER, "ta");

        Vendor vendor = new Vendor();
        vendor.setOwnerUserId(owner.getId());
        vendor.setVendorType(VendorType.FOOD);
        vendor.setName(hotelName);
        vendor.setDescription(description);
        vendor.setPhone(phone);
        vendor.setLat(lat);
        vendor.setLng(lng);
        vendor.setAddressText(addressText);
        vendor.setStatus(status);
        vendor.setOpen(isOpen);
        vendor.setAvgPrepMinutes(prepMinutes);
        vendor.setCommissionPercent(15);
        vendor.setMinOrderAmount(minOrderPaise);
        vendor = vendorRepository.saveAndFlush(vendor);

        for (MenuSeed category : categories) {
            UUID categoryId = UUID.randomUUID();
            jdbcTemplate.update(
                    "INSERT INTO menu_categories (id, vendor_id, name, sort_order) VALUES (?, ?, ?, ?)",
                    categoryId, vendor.getId(), category.name(), category.sortOrder());

            int itemOrder = 1;
            for (ItemSeed item : category.items()) {
                jdbcTemplate.update(
                        """
                        INSERT INTO menu_items
                            (id, vendor_id, category_id, name, description, price_paise, is_veg, is_available, sort_order)
                        VALUES (?, ?, ?, ?, ?, ?, ?, true, ?)
                        """,
                        UUID.randomUUID(), vendor.getId(), categoryId,
                        item.name(), item.description(), item.pricePaise(), item.isVeg(), itemOrder++);
            }
        }
    }

    private void seedRider(
            String phone,
            String name,
            String vehicleType,
            String vehicleNumber,
            ApprovalStatus status,
            boolean isOnline,
            Double lat,
            Double lng) {
        User riderUser = upsertUser(phone, name, UserRole.DELIVERY_PARTNER, "ta");
        DeliveryPartner partner = new DeliveryPartner();
        partner.setUserId(riderUser.getId());
        partner.setVehicleType(vehicleType);
        partner.setVehicleNumber(vehicleNumber);
        partner.setStatus(status);
        partner.setOnline(isOnline);
        partner.setLastLat(lat);
        partner.setLastLng(lng);
        deliveryPartnerRepository.save(partner);
    }

    private record MenuSeed(String name, int sortOrder, List<ItemSeed> items) {
    }

    private record ItemSeed(String name, String description, int pricePaise, boolean isVeg) {
    }
}
