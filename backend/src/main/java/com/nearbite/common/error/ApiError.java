package com.nearbite.common.error;

import java.time.Instant;
import java.util.Map;

public record ApiError(
        Instant timestamp,
        int status,
        String code,
        String message,
        String path,
        Map<String, String> fieldErrors,
        Object details
) {
    public static ApiError of(int status, String code, String message, String path) {
        return new ApiError(Instant.now(), status, code, message, path, Map.of(), null);
    }

    public static ApiError of(int status, String code, String message, String path, Object details) {
        return new ApiError(Instant.now(), status, code, message, path, Map.of(), details);
    }
}
