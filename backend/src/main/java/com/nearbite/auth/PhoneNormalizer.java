package com.nearbite.auth;

import com.nearbite.common.error.ApiException;
import java.util.regex.Pattern;
import org.springframework.http.HttpStatus;

public final class PhoneNormalizer {

    private static final Pattern E164 = Pattern.compile("^\\+[1-9]\\d{7,14}$");

    private PhoneNormalizer() {
    }

    public static String normalize(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_PHONE", "Phone number is required");
        }
        String cleaned = raw.replaceAll("[\\s\\-()]", "");
        if (cleaned.matches("^[6-9]\\d{9}$")) {
            cleaned = "+91" + cleaned;
        } else if (cleaned.matches("^91[6-9]\\d{9}$")) {
            cleaned = "+" + cleaned;
        }
        if (!E164.matcher(cleaned).matches()) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_PHONE",
                    "Enter a valid mobile number (e.g., 9876543210 or +919876543210)");
        }
        return cleaned;
    }

    public static String mask(String phone) {
        if (phone == null || phone.length() < 4) {
            return "***";
        }
        return "***" + phone.substring(phone.length() - 4);
    }
}
