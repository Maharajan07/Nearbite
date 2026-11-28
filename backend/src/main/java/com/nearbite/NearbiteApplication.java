package com.nearbite;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@ConfigurationPropertiesScan("com.nearbite")
@EnableScheduling
public class NearbiteApplication {

    public static void main(String[] args) {
        SpringApplication.run(NearbiteApplication.class, args);
    }
}
