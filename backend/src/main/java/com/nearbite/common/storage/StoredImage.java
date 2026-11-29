package com.nearbite.common.storage;

public record StoredImage(
        String url,
        String thumbUrl,
        String blurDataUrl,
        int width,
        int height,
        long sizeBytes
) {
}
