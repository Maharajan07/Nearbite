package com.nearbite.common.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "nearbite.brand")
public record BrandProperties(
        String name,
        String tamilName,
        String tagline,
        String supportPhone,
        String supportEmail,
        String primaryColor
) {
}
