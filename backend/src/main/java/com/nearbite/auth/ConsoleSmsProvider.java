package com.nearbite.auth;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Service;

@Service
@ConditionalOnProperty(name = "nearbite.sms.provider", havingValue = "console", matchIfMissing = true)
public class ConsoleSmsProvider implements SmsProvider {

    private static final Logger log = LoggerFactory.getLogger(ConsoleSmsProvider.class);
    private final Environment environment;

    public ConsoleSmsProvider(Environment environment) {
        this.environment = environment;
    }

    @Override
    public void sendOtp(String phone, String otp) {
        if (environment.acceptsProfiles(Profiles.of("prod"))) {
            // Never log OTPs in production profile.
            log.error("ConsoleSmsProvider is active in prod profile; OTP suppressed for {}", PhoneNormalizer.mask(phone));
            return;
        }
        log.info("[DEV OTP] phone={} otp={}", phone, otp);
    }
}
