package com.nearbite.common.validation;

import com.nearbite.common.error.ApiException;
import java.text.Normalizer;
import java.util.regex.Pattern;
import org.springframework.http.HttpStatus;

public final class TextSanitizer {

    private static final Pattern CONTROL_CHARS = Pattern.compile("[\\p{Cntrl}&&[^\n\t]]");
    private static final Pattern HTML_TAGS = Pattern.compile("<[^>]*>");
    private static final Pattern MULTI_SPACE = Pattern.compile("[ \\t\\x0B\\f\\r]+");

    private TextSanitizer() {
    }

    public static String sanitize(String raw, int maxLength) {
        if (raw == null) {
            return null;
        }
        String cleaned = Normalizer.normalize(raw, Normalizer.Form.NFC);
        cleaned = CONTROL_CHARS.matcher(cleaned).replaceAll("");
        cleaned = HTML_TAGS.matcher(cleaned).replaceAll("");
        cleaned = MULTI_SPACE.matcher(cleaned).replaceAll(" ").trim();
        if (cleaned.isEmpty()) {
            return null;
        }
        if (cleaned.length() > maxLength) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "TEXT_TOO_LONG",
                    "Text must be at most " + maxLength + " characters");
        }
        return cleaned;
    }

    public static String sanitizeRequired(String raw, int minLength, int maxLength, String fieldName) {
        String cleaned = sanitize(raw, maxLength);
        if (cleaned == null || cleaned.length() < minLength) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_TEXT",
                    fieldName + " must be between " + minLength + " and " + maxLength + " characters");
        }
        return cleaned;
    }
}
