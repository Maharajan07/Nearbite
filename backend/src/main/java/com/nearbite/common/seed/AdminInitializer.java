package com.nearbite.common.seed;

import com.nearbite.auth.PhoneNormalizer;
import com.nearbite.user.User;
import com.nearbite.user.UserRepository;
import com.nearbite.user.UserRole;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

@Component
@Order(1)
public class AdminInitializer implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AdminInitializer.class);

    private final UserRepository userRepository;
    private final SeedProperties seedProperties;

    public AdminInitializer(UserRepository userRepository, SeedProperties seedProperties) {
        this.userRepository = userRepository;
        this.seedProperties = seedProperties;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (seedProperties.adminPhone() == null || seedProperties.adminPhone().isBlank()) {
            return;
        }
        String phone = PhoneNormalizer.normalize(seedProperties.adminPhone());
        if (userRepository.findByPhone(phone).isPresent()) {
            return;
        }

        User admin = new User();
        admin.setPhone(phone);
        admin.setName(seedProperties.adminName() != null && !seedProperties.adminName().isBlank()
                ? seedProperties.adminName()
                : "Nearbite Admin");
        admin.setRole(UserRole.ADMIN);
        admin.setLanguage("en");
        admin.setActive(true);
        userRepository.save(admin);

        log.info("Seeded ADMIN account for {}", PhoneNormalizer.mask(phone));
    }
}
