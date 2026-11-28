package com.nearbite.common.health;

import com.nearbite.common.config.BrandProperties;
import java.sql.Connection;
import java.time.Instant;
import javax.sql.DataSource;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.redis.connection.RedisConnection;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/health")
public class HealthController {

    private final BrandProperties brandProperties;
    private final ObjectProvider<DataSource> dataSourceProvider;
    private final ObjectProvider<RedisConnectionFactory> redisFactoryProvider;

    public HealthController(
            BrandProperties brandProperties,
            ObjectProvider<DataSource> dataSourceProvider,
            ObjectProvider<RedisConnectionFactory> redisFactoryProvider) {
        this.brandProperties = brandProperties;
        this.dataSourceProvider = dataSourceProvider;
        this.redisFactoryProvider = redisFactoryProvider;
    }

    @GetMapping
    public ResponseEntity<HealthResponse> health() {
        String dbStatus = checkDatabase();
        String redisStatus = checkRedis();
        boolean healthy = "UP".equals(dbStatus);
        HealthResponse response = new HealthResponse(
                healthy ? "UP" : "DEGRADED",
                brandProperties.name(),
                brandProperties.tamilName(),
                brandProperties.tagline(),
                dbStatus,
                redisStatus,
                Instant.now());
        return healthy ? ResponseEntity.ok(response) : ResponseEntity.status(503).body(response);
    }

    private String checkDatabase() {
        DataSource dataSource = dataSourceProvider.getIfAvailable();
        if (dataSource == null) {
            return "UNKNOWN";
        }
        try (Connection connection = dataSource.getConnection()) {
            return connection.isValid(2) ? "UP" : "DOWN";
        } catch (Exception ex) {
            return "DOWN";
        }
    }

    private String checkRedis() {
        RedisConnectionFactory factory = redisFactoryProvider.getIfAvailable();
        if (factory == null) {
            return "NOT_CONFIGURED";
        }
        try (RedisConnection connection = factory.getConnection()) {
            String pong = connection.ping();
            return "PONG".equalsIgnoreCase(pong) ? "UP" : "DOWN";
        } catch (Exception ex) {
            return "DOWN";
        }
    }
}
