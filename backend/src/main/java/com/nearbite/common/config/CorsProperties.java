package com.nearbite.common.config;

import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "nearbite.cors")
public record CorsProperties(List<String> allowedOrigins) {
}
