package com.nearbite.common.storage;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "nearbite.storage")
public record StorageProperties(
        String provider,
        String localDir,
        long maxBytes
) {
}
