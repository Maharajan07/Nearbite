package com.nearbite.common.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI nearbiteOpenApi(BrandProperties brand) {
        return new OpenAPI()
                .info(new Info()
                        .title(brand.name() + " API")
                        .description(brand.tagline())
                        .version("v1")
                        .contact(new Contact().email(brand.supportEmail())));
    }
}
