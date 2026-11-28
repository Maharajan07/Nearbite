package com.nearbite.auth;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/**
 * Production India DLT-compliant MSG91 Flow API integration point.
 * Configure MSG91_AUTH_KEY, MSG91_TEMPLATE_ID, and MSG91_SENDER_ID when enabling nearbite.sms.provider=msg91.
 */
@Service
@ConditionalOnProperty(name = "nearbite.sms.provider", havingValue = "msg91")
public class Msg91SmsProvider implements SmsProvider {

    private static final Logger log = LoggerFactory.getLogger(Msg91SmsProvider.class);

    @Override
    public void sendOtp(String phone, String otp) {
        // Never log raw OTPs.
        log.info("MSG91 Flow dispatch requested for {}", PhoneNormalizer.mask(phone));
        throw new UnsupportedOperationException("Configure MSG91 HTTP client credentials before enabling prod SMS");
    }
}
